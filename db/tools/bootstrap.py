"""首次部署。先使用 JDK 17 打包 backend，再运行本工具。"""
import argparse
import json
from check_schema_consistency import snapshot, digest
from contextlib import contextmanager
from getpass import getpass
import os
from pathlib import Path
import re
import subprocess
import tempfile
import zipfile

import pymysql

HERE = Path(__file__).resolve().parent


def secret(key):
    value = os.getenv(key)
    if not value:
        value = getpass(key + ': ')
        if value != getpass('再次输入: '):
            raise SystemExit('两次密码不一致')
    if not 12 <= len(value) <= 64 or len(value.encode()) > 72 or value.strip() != value:
        raise SystemExit('初始密码须为 12–64 位，最多 72 个 UTF-8 字节，首尾不能留空')
    return value


@contextmanager
def encoder():
    jar = HERE.parents[1]/'backend/target/activity-manage-backend-1.0.0.jar'
    with tempfile.TemporaryDirectory() as tmp:
        with zipfile.ZipFile(jar) as src:
            for item in src.namelist():
                if item.startswith(('BOOT-INF/lib/', 'BOOT-INF/classes/')):
                    src.extract(item, tmp)
        cp = os.pathsep.join(['.', 'BOOT-INF/classes', 'BOOT-INF/lib/*'])
        subprocess.run(['javac','-encoding','UTF-8','-proc:none','-cp',cp,str(HERE/'EncodePassword.java'),'-d','.'],cwd=tmp,check=True)
        def encode(password):
            value = subprocess.run(['java','-cp',cp,'EncodePassword'],cwd=tmp,input=password.encode(),
                                   stdout=subprocess.PIPE,check=True).stdout.decode()
            if not re.fullmatch(r'\$2[aby]\$\d\d\$[./A-Za-z0-9]{53}',value):
                raise SystemExit('密码编码失败')
            return value
        yield encode


@contextmanager
def target(name):
    if not re.fullmatch('[A-Za-z0-9_]{1,64}',name):
        raise SystemExit('请明确指定新库名称')
    with pymysql.connect(host=os.getenv('DB_HOST','127.0.0.1'),port=int(os.getenv('DB_PORT','3306')),
                         user=os.getenv('DB_USERNAME','root'),password=os.getenv('DB_PASSWORD') or getpass('MySQL 密码: '),
                         database=name,charset='utf8mb4',autocommit=False) as db:
        baseline = json.loads((HERE.parent/'baseline.json').read_text(encoding='utf8'))
        if digest(snapshot(db)) != baseline['structure_sha256']:
            raise SystemExit('初始化前请核对数据库基线 '+baseline['version'])
        # 同时验证投影视图可解析，避免依赖对象缺失或读取权限不足。
        with db.cursor() as cur:
            for projection in ('wf_admin_rule','wf_admin_flow','wf_admin_step','wf_admin_decision',
                               'wf_finance_rule','wf_fund_flow','wf_fund_step','wf_expense_step'):
                cur.execute('SELECT * FROM '+projection+' LIMIT 0')
            cur.execute("""SELECT d.id FROM role_directory d
                           WHERE d.base_id IS NOT NULL AND d.scope='GLOBAL' AND d.code='ADMIN'
                           AND d.enabled=1 AND d.deleted=0 FOR UPDATE""")
            if cur.rowcount != 1:
                raise SystemExit('请先初始化完整的内置角色目录')
            yield cur,cur.fetchone()[0]
        db.commit()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--database',required=True)
    parser.add_argument('--username',required=True)
    args = parser.parse_args()
    if not re.fullmatch('[a-zA-Z][a-zA-Z0-9_]{2,29}',args.username):
        parser.error('账号为 3–30 位字母、数字或下划线，以字母开头')
    with target(args.database) as (cur,role):
        if cur.execute('SELECT id FROM sys_user LIMIT 1 FOR UPDATE'):
            raise SystemExit('已有账号，拒绝初始化或更改管理员')
        with encoder() as encode:
            hashed = encode(secret('ADMIN_INITIAL_PASSWORD'))
        cur.execute("""INSERT INTO sys_user(username,password,real_name,status,must_change_password)
                       VALUES (%s,%s,'平台管理员',1,1)""",(args.username,hashed))
        cur.execute("INSERT INTO role_assignment(kind,user_id,directory_id) VALUES ('GLOBAL',%s,%s)",(cur.lastrowid,role))
    print('平台管理员已初始化，首次登录必须更改密码')


if __name__ == '__main__':
    main()
