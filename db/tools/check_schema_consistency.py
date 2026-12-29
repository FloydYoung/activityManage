"""只读对比两库，或按 db/baseline.json 校验单库。Python 3.9+，pip install pymysql。"""
import argparse
from collections import Counter
from getpass import getpass
from pathlib import Path
import hashlib
import json
import os
import re
import sys

import pymysql

ROOT = Path(__file__).resolve().parents[1]


def rows(db, sql):
    with db.cursor() as cur:
        cur.execute(sql)
        return cur.fetchall()


def normal(sql, name):
    # 保留引号内常量、大小写、表达式和列顺序。SHOW CREATE 已由 MySQL 规范化。
    sql = sql.replace(chr(96)+name+chr(96)+'.', '')
    sql = re.sub(r'DEFINER=\x60[^\x60]*\x60@\x60[^\x60]*\x60 ', '', sql)
    return ' '.join(re.findall(r"'(?:''|\\.|[^'\\])*'|\x60[^\x60]*\x60|[^\s'\x60]+", sql))


def snapshot(db):
    name, charset, coll = rows(db,'SELECT DATABASE(),@@character_set_database,@@collation_database')[0]
    objects = {('库默认值','字符集'): (charset,coll)}
    for table, kind in rows(db, 'SHOW FULL TABLES'):
        ident = chr(96)+table.replace(chr(96),chr(96)*2)+chr(96)
        if kind == 'VIEW':
            view = rows(db,'SHOW CREATE VIEW '+ident)[0]
            objects['视图',table] = normal(view[1],name)
            continue
        ddl = rows(db,'SHOW CREATE TABLE '+ident)[0][1]
        # 同时核对实际字符集和排序规则，避免遗漏继承表默认值的列。
        metadata = {r[0]:r[1:] for r in rows(db,
            'SELECT column_name,character_set_name,collation_name FROM information_schema.columns '
            'WHERE table_schema=DATABASE() AND table_name='+db.escape(table))}
        lines = ddl.splitlines()
        objects['表',table] = normal(re.sub(r' AUTO_INCREMENT=\d+', '',lines[-1]),name)
        pos = 0
        auto = Counter()
        for line in lines[1:-1]:
            part = normal(line.strip().removesuffix(','),name)
            names = re.findall(r'\x60([^\x60]+)\x60',part)
            if part.startswith(chr(96)):
                # MySQL 会在重建后显式列出原本由 COLLATE 隐含的字符集。
                part = re.sub(r'^(\x60[^\x60]+\x60 \w+(?:\([^)]*\))?) CHARACTER SET (\w+) COLLATE \2_', r'\1 COLLATE \2_', part)
                pos += 1
                key, value = ('字段',table+'.'+names[0]), (pos,part,*metadata[names[0]])
            elif part.startswith('PRIMARY KEY'):
                key, value = ('主键',table),part
            elif part.startswith('CONSTRAINT'):
                typ = '外键' if 'FOREIGN KEY' in part else 'CHECK'
                label = names[0]
                if re.fullmatch(re.escape(table)+r'_(?:ibfk|chk)_\d+',label):
                    part = re.sub(r'^CONSTRAINT \x60[^\x60]+\x60 ', '',part)
                    label = hashlib.sha256(part.encode()).hexdigest()[:16]
                    auto[label] += 1
                    label += '#'+str(auto[label])
                key, value = (typ,table+'.'+label),part
            elif re.match(r'^(UNIQUE |FULLTEXT |SPATIAL )?KEY ',part):
                key, value = ('索引',table+'.'+names[0]),part
            else:
                raise ValueError('无法解析 '+table+' 的定义')
            if key in objects:
                raise ValueError('对象重复 '+str(key))
            objects[key] = value
    return objects


def digest(objects):
    return hashlib.sha256(json.dumps(sorted(objects.items()),ensure_ascii=False).encode()).hexdigest()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('reference')
    parser.add_argument('candidate',nargs='?')
    parser.add_argument('--host',default=os.getenv('DB_HOST','127.0.0.1'))
    parser.add_argument('--port',type=int,default=int(os.getenv('DB_PORT','3306')))
    parser.add_argument('--user',default=os.getenv('DB_USERNAME','root'))
    args=parser.parse_args()
    pw=os.getenv('DB_PASSWORD') or getpass('MySQL 密码: ')
    manifest=json.loads((ROOT/'baseline.json').read_text(encoding='utf8'))
    def read(name):
        with pymysql.connect(host=args.host,port=args.port,user=args.user,password=pw,database=name,
                             charset='utf8mb4',autocommit=None) as db:
            obj=snapshot(db)
            print(name, dict(Counter(t for t,k in obj)))
            matches=digest(obj)==manifest['structure_sha256']
            print('结构匹配 '+manifest['version'] if matches else '结构与基线不同，不能据此判断已执行的历史迁移')
            if ('表','role_assignment_history') in obj:
                # Built-in grants may have been removed. Only compare live references
                # by immutable identity, never by a subsequent user/role match.
                invalid = rows(db, """
                    SELECT COUNT(*) FROM role_assignment_history h
                    LEFT JOIN role_assignment a ON a.id=h.assignment_id
                    WHERE (a.id IS NOT NULL AND (a.kind<>h.kind OR a.user_id<>h.user_id
                           OR NOT (a.organization_id <=> h.organization_id)))
                       OR (h.legacy_source IS NOT NULL AND h.legacy_source<>
                           IF(h.kind IN ('GLOBAL','ORG'),h.kind,'CUSTOM'))
                """)[0][0]
                if invalid:
                    print('授权历史来源或关联不一致',invalid)
                    matches=False
            if matches:
                for table, invalid in [
                    ('activity_requirement', '(major_id IS NOT NULL)+(grade_id IS NOT NULL)+(class_id IS NOT NULL)+(tag_id IS NOT NULL)<>1'),
                    ('participation_scope', '(activity_id IS NULL)=(application_id IS NULL)'),
                    ('sys_file', 'NOT (BINARY url <=> BINARY concat("/files/",route_kind,"/",storage_name))')
                ]:
                    if rows(db, f'SELECT 1 FROM {table} WHERE {invalid} LIMIT 1'):
                        print('v45 业务约束不一致', table)
                        matches=False
            if ('表','function_permission') in obj:
                codes={x[0] for x in rows(db,'SELECT code FROM function_permission')}
                if not set(manifest['permission_markers'])<=codes:
                    print('缺少 v38 权限字典标记')
                    matches=False
            if matches:
                for scope, view, grants in [('GLOBAL','builtin_global_role','global_builtin_assignment'),
                                            ('ORGANIZATION','builtin_org_role','org_builtin_assignment')]:
                    actual = sorted(r[0] for r in rows(db, 'SELECT role_code FROM '+view))
                    missing = rows(db, f'SELECT COUNT(*) FROM {grants} g LEFT JOIN {view} d ON d.id=g.role_id WHERE d.id IS NULL')[0][0]
                    if actual != manifest['builtin_roles'][scope] or missing:
                        print(scope,'内置目录或授权作用域不匹配',missing)
                        matches=False
            if matches:
                sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
                from migration_v45 import verify
                verify(db)
            return obj,matches
    left,ok=read(args.reference)
    if not args.candidate:
        return int(not ok)
    right,valid=read(args.candidate)
    passed=Counter()
    errors=0
    for key in sorted(left.keys()|right.keys()):
        if left.get(key)==right.get(key):
            passed[key[0]]+=1
        else:
            errors+=1
            print('缺失' if key not in right else '新增' if key not in left else '定义差异', *key)
    print('对比通过',sum(passed.values()),dict(passed),'差异',errors)
    return int(errors!=0 or not ok or not valid)


if __name__=='__main__':
    sys.exit(main())
