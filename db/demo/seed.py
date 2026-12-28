"""仅限本机、刚初始化管理员的独立开发或演示库。"""
import argparse
from datetime import datetime, timedelta
import json
import os
from pathlib import Path
import sys

sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'tools'))
from bootstrap import target, encoder, secret


def populate(cur):
    def insert(table, **fields):
        cols = ','.join(fields)
        values = ','.join(['%s']*len(fields))
        cur.execute(f'INSERT INTO {table} ({cols}) VALUES ({values})',tuple(fields.values()))
        return cur.lastrowid

    cur.execute('SELECT scope,code,id FROM role_directory WHERE base_id IS NOT NULL AND enabled=1 AND deleted=0')
    roles = {(scope,code):rid for scope,code,rid in cur.fetchall()}
    school = insert('organization',org_code='DEMO_S',org_type='SCHOOL',org_name='模拟大学')
    college = insert('organization',org_code='DEMO_C',org_type='COLLEGE',org_name='模拟信息学院',parent_id=school)
    dept = insert('organization',org_code='DEMO_D',org_type='DEPARTMENT',org_name='模拟计算机系',parent_id=college)
    major = insert('major',organization_id=dept,major_code='DEMO_CS',major_name='计算机科学与技术')
    grade = insert('grade',major_id=major,grade_name=str(datetime.now().year)+'级')
    group = insert('student_class',grade_id=grade,class_name='模拟一班')
    with encoder() as encode:
        def account(login,name,org,role):
            pw = encode(secret(login.upper()+'_PASSWORD'))
            user = insert('sys_user',username=login,password=pw,real_name=name,status=1,must_change_password=1)
            member = insert('sys_user_organization',user_id=user,organization_id=org,is_primary=1,status=1)
            if role in ('STUDENT','ACTIVITY_OWNER'):
                insert('role_assignment',kind='GLOBAL',user_id=user,directory_id=roles['GLOBAL',role])
            if role!='STUDENT':
                insert('role_assignment',kind='ORG',membership_id=member,user_id=user,organization_id=org,directory_id=roles['ORGANIZATION',role],enabled=1)
            return user

        student = account('990000001','模拟学生',dept,'STUDENT')
        insert('student',user_id=student,student_no='990000001',class_id=group)
        owner = account('demo_owner','模拟负责人',college,'ACTIVITY_OWNER')
        account('demo_college','模拟学院管理员',college,'ADMIN')
        account('demo_school','模拟校管理员',school,'ADMIN')
        account('demo_approver','模拟财务审批员',college,'FINANCE_APPROVER')
        account('demo_manager','模拟财务管理员',college,'FINANCE_MANAGER')

    rule = dict(name='模拟学院立项',type='COLLEGE',enabled=True,priority=1,min='0',allowGlobal=False,
                allowWithdraw=True,steps=[dict(type='COLLEGE',name='学院审批'),dict(type='SCHOOL',name='学校审批')])
    insert('activity_approval_rule',rule_name=rule['name'],organization_type='COLLEGE',min_budget=0,
           enabled=1,sort_order=1,definition=json.dumps(rule))
    fund = dict(name='模拟学院经费',type='COLLEGE',enabled=True,priority=1,min='0.01',
                steps=[dict(type='COLLEGE',name='学院财务审批')])
    insert('activity_fund_approval_rule',definition=json.dumps(fund))
    campus = insert('campus',code='DEMO',name='模拟校区')
    kind = insert('venue_type',code='DEMO',name='模拟报告厅')
    insert('venue',campus_id=campus,type_id=kind,code='DEMO_01',name='模拟学术厅',capacity=80,
           address='模拟楼一层',opening_time='08:00',closing_time='21:00',status='ENABLED')
    start = (datetime.now()+timedelta(days=7)).replace(hour=14,minute=0,second=0,microsecond=0)
    cur.execute("SELECT id FROM activity_type WHERE type_code='LECTURE' AND status=1")
    activity = insert('activity',activity_name='校园科技讲座（模拟草稿）',type_id=cur.fetchone()[0],
                      start_time=start,end_time=start+timedelta(hours=2),signup_end_time=start-timedelta(hours=1),
                      max_participants=50,creator_id=owner,status=0,location='模拟学术厅')
    insert('activity_organization',activity_id=activity,organization_id=college,organization_role='HOST')


if __name__=='__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--database',required=True)
    parser.add_argument('--environment',required=True,choices=['dev','demo'])
    parser.add_argument('--confirm-demo',action='store_true',required=True)
    args = parser.parse_args()
    if not args.database.endswith('_'+args.environment) or os.getenv('DB_HOST','127.0.0.1')!='127.0.0.1':
        parser.error('仅允许本机且库名以后缀 _dev 或 _demo 匹配环境')
    with target(args.database) as (cur,role):
        cur.execute('SELECT COUNT(*) FROM sys_user')
        if cur.fetchone()[0]!=1 or not cur.execute('SELECT user_id FROM global_builtin_assignment WHERE role_id=%s',(role,)):
            raise SystemExit('仅适用于只初始化过平台管理员的空白环境')
        for table in ['organization','activity','student','major','campus','venue_type','activity_approval_rule','activity_fund_approval_rule']:
            if cur.execute(f'SELECT id FROM {table} LIMIT 1'):
                raise SystemExit('已有数据，停止导入 '+table)
        populate(cur)
    print('演示场景已创建，所有模拟账号首次登录须改密')
