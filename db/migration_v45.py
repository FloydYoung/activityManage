"""MySQL 8.0.22，先停写并恢复核验独立备份。DDL 中断必须按 baseline.json 恢复到新库。"""
import argparse
import os
import sys
from getpass import getpass
from pathlib import Path

import pymysql
sys.path.insert(0, str(Path(__file__).resolve().parent / 'tools'))
from check_schema_consistency import snapshot, digest, rows
from migration_v43_database_optimization import data

V44 = 'b824a2069bbfd5aaf45c0996202fca0fc9138b3a7cdc59054f1662b10013076e'
V45 = 'e447ed07392c61818d37dc1a034e1ecaac4e678ed5289a06bc5e088018f04a27'
old='activity_approval_rule activity_approval_instance activity_approval_node activity_approval_record activity_fund_approval_rule activity_fund_approval_instance activity_fund_approval_node activity_expense_step'.split()
views='wf_admin_rule wf_admin_flow wf_admin_step wf_admin_decision wf_finance_rule wf_fund_flow wf_fund_step wf_expense_step'.split()

def require(ok, reason):
    if not ok:
        raise RuntimeError(reason)


def verify_mapping(db):
    # 行政主键保持不变。规则以域和原号复合定位，财务和单据反查旧主键。
    for index, (table, view) in enumerate(zip(old, views)):
        cols = [col[0] for col in rows(db, 'SHOW COLUMNS FROM '+table)]
        source = ' FROM '+view+' v'
        fields = ['v.'+name for name in cols]
        if index == 5:
            fields[0] = 'i.legacy_id'
            source += ' JOIN workflow_instance i ON i.id=v.id'
        if index in (6, 7):
            fields[0] = 'n.legacy_id'
            source += ' JOIN workflow_node n ON n.id=v.id'
            if index == 6:
                fields[1] = 'i.legacy_id'
                source += ' JOIN workflow_instance i ON i.id=n.instance_id'
        before = rows(db, 'SELECT * FROM '+table+' ORDER BY id')
        after = rows(db, 'SELECT '+','.join(fields)+source+' ORDER BY 1')
        require(list(before)==list(after), '逐列映射不一致 '+table)
        print(table, len(after))
    require(not rows(db, """
        SELECT 1 FROM workflow_node a JOIN workflow_node b ON a.instance_id=b.instance_id
        AND a.node_sequence<b.node_sequence WHERE a.kind IN ('PURCHASE','CLAIM')
        AND ((a.node_status<>'APPROVED' AND b.node_status<>'CANCELLED'
             AND NOT (a.node_status IN ('PENDING','WAITING') AND b.node_status='WAITING'))
             OR a.process_time>b.process_time) LIMIT 1
    """), '旧费用步骤与原执行顺序不符，禁止猜测顺序')


def verify(db):
    for sql in [
        """SELECT 1 FROM workflow_instance i LEFT JOIN workflow_node n
           ON n.instance_id=i.id AND n.node_status='PENDING'
           WHERE (i.stage IN ('PENDING','PENDING_APPROVAL'))<>(n.id IS NOT NULL)
              OR (n.id IS NOT NULL AND NOT(n.node_sequence<=>i.current_step))""",
        """SELECT 1 FROM workflow_fund_detail d LEFT JOIN workflow_instance i
           ON i.fund_id=d.fund_id AND i.version=d.version WHERE i.id IS NULL""",
        """SELECT 1 FROM activity_fund_disbursement p LEFT JOIN workflow_instance i
           ON i.fund_id=p.fund_id AND i.version=p.version WHERE i.id IS NULL OR i.stage<>'APPROVED'""",
        """SELECT 1 FROM workflow_node n LEFT JOIN workflow_record r ON r.node_id=n.id
           WHERE n.node_status IN ('APPROVED','REJECTED','RETURNED') AND r.id IS NULL""",
        """SELECT 1 FROM activity_fund_application f WHERE paid_amount>approved_amount
           OR used_amount+awaiting_amount>approved_amount
           OR paid_amount<>(SELECT COALESCE(SUM(amount),0) FROM activity_fund_disbursement WHERE fund_id=f.id)""",
        """SELECT 1 FROM business_exception e LEFT JOIN activity a ON a.id=e.activity_id
           WHERE e.present=1 AND e.activity_id IS NOT NULL AND a.id IS NULL"""
    ]:
        require(not rows(db,sql+' LIMIT 1'), '完整性异常 '+sql)


def normalize_payment_index(db):
    # InnoDB 会重建自动创建的外键索引，而 mysqldump 恢复后同名索引变为显式索引。
    names = [r[0] for r in rows(db, """
        SELECT index_name FROM information_schema.statistics
        WHERE table_schema=DATABASE() AND table_name='activity_fund_disbursement'
        GROUP BY index_name HAVING GROUP_CONCAT(column_name ORDER BY seq_in_index)='fund_id,version'
    """)]
    if names==['fk_disbursement_version']:
        rows(db, 'ALTER TABLE activity_fund_disbursement RENAME INDEX fk_disbursement_version TO fund_id_2')
    else:
        require(names==['fund_id_2'], '拨付版本索引不匹配')


def run(db, apply=False):
    signature=digest(snapshot(db))
    if signature==V45:
        verify(db)
        print('v45 已生效')
        return
    require(signature==V44, '基线不符或迁移中断，请停止写入并恢复已核验的 v44 备份')
    require(rows(db,'SELECT @@foreign_key_checks,@@unique_checks')[0]==(1,1),'必须开启约束')
    require(not rows(db,'SELECT 1 FROM tag t JOIN tag_category c ON c.id=t.category_id WHERE t.tag_type<>c.tag_type'),'标签分类不匹配')
    require(not rows(db,"SELECT 1 FROM activity_expense d WHERE kind IN ('PURCHASE','CLAIM') AND NOT EXISTS(SELECT 1 FROM activity_expense_step s WHERE s.doc=d.id)"),'存在没有审批步骤的费用单')
    if not apply:
        print('v44 基线通过，未执行迁移')
        return
    sql=Path(__file__).with_name('migration_v45_unified_workflow.sql').read_text('utf8')
    def execute(script):
        for stmt in script.split(';'):
            if stmt.strip():
                rows(db,stmt)
    def unaffected():
        return {k:h for k,h in data(db).items() if k not in old and not k.startswith('workflow_') and k!='special_grant'}
    grants=rows(db,'SELECT * FROM special_grant ORDER BY id')
    original=unaffected()
    prepare, rest=sql.split('-- SWITCH')
    switch, retire=rest.split('-- RETIRE')
    execute(prepare)
    verify_mapping(db)
    verify(db)
    execute(switch)
    normalize_payment_index(db)
    require(grants==tuple(r[:-1] for r in rows(db,'SELECT * FROM special_grant ORDER BY id')) or not grants and not rows(db,'SELECT 1 FROM special_grant'),'专项授权差异')
    require(unaffected()==original,'原业务数据发生变化')
    # 删除旧结构前先核验完整目标签名。
    target = {key:value for key,value in snapshot(db).items() if key[1].split('.')[0] not in old}
    require(digest(target)==V45,'目标结构不符，未删除旧表')
    execute(retire)
    require(digest(snapshot(db))==V45,'迁移后结构不一致，请按备份恢复')
    verify(db)


if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('database')
    parser.add_argument('--apply',action='store_true')
    args=parser.parse_args()
    with pymysql.connect(host='127.0.0.1',user=os.getenv('DB_USERNAME','root'),
                         password=os.getenv('DB_PASSWORD') or getpass(),database=args.database,autocommit=True) as db:
        run(db,args.apply)
