package com.xingong.activitymanage.activity.application;

import org.apache.ibatis.annotations.*;
import java.math.BigDecimal;
import java.util.*;

@Mapper
public interface ApprovalMapper {
    record Definition(Long id,String definition,String name,int priority) {}
    record Org(Long id,Long parentId,String name,String type) {}
    record Actor(Long id,String name,boolean localAdmin,boolean globalAdmin) {}
    class Flow {
        public Long id;
        public int applicationVersion,currentStep;
        public boolean allowWithdraw,allowGlobal;
    }
    record Node(Long id,Long organizationId,String organizationName,String nodeName,int nodeSequence,String nodeStatus) {}

    @Select("""
        SELECT h.id,h.created,h.organization_id,h.user_id,h.operator_id,h.old_role,h.new_role,h.old_status,h.new_status,
        h.old_expires_at,h.new_expires_at,COALESCE(u.real_name,u.username,h.user_id) person,COALESCE(a.real_name,a.username,h.operator_id) operatorName,
        r.role_code beforeCode,t.role_code afterCode FROM role_assignment_history h
        LEFT JOIN sys_user u ON u.id=h.user_id LEFT JOIN sys_user a ON a.id=h.operator_id
        LEFT JOIN builtin_org_role r ON r.base_id=h.old_role LEFT JOIN builtin_org_role t ON t.base_id=h.new_role
        WHERE h.kind='ORG' AND h.organization_id=#{org} ORDER BY h.created DESC,h.id DESC
        """)
    List<Map<String,Object>> history(long org);

    @Select("SELECT * FROM approval_staff")
    List<Map<String,Object>> allStaff();

    String RULE="SELECT id,CAST(definition AS CHAR CHARACTER SET utf8mb4) definition,rule_name name,sort_order priority FROM wf_admin_rule ";
    @Select(RULE+"ORDER BY sort_order,id")
    List<Definition> rules();
    String MATCH_RULE=RULE+"""
        WHERE enabled=1 AND organization_type=#{type}
        AND (organization_id IS NULL OR organization_id=#{organizationId})
        AND (activity_type_id IS NULL OR activity_type_id=#{activityType})
        AND min_budget<=#{amount} AND (max_budget IS NULL OR max_budget>#{amount})
        ORDER BY sort_order,activity_type_id IS NULL,(organization_id IS NULL)
        """;
    @Select(MATCH_RULE+" LIMIT 2")
    List<Definition> candidates(@Param("type") String type,@Param("organizationId") Long organizationId,
            @Param("activityType") Long activityType,@Param("amount") BigDecimal amount);
    @Select(MATCH_RULE+" LIMIT 2 FOR UPDATE")
    List<Definition> lockCandidates(@Param("type") String type,@Param("organizationId") Long organizationId,
            @Param("activityType") Long activityType,@Param("amount") BigDecimal amount);

    @Insert("INSERT INTO workflow_rule(domain,definition,create_time,update_time) VALUES('ADMIN',#{json},NOW(),NOW())")
    void addRule(ApprovalRule rule,String json);
    @Update("UPDATE workflow_rule SET definition=#{json},revision=revision+1 WHERE id=#{rule.id} AND domain='ADMIN'")
    int updateRule(ApprovalRule rule,String json);

    @Select("SELECT id,parent_id,org_name,org_type FROM organization WHERE id=#{id} AND status=1 FOR SHARE")
    Org org(Long id);

    @Select(RULE+"WHERE id=#{id} FOR UPDATE")
    Definition lockedRule(long id);
    @Select("SELECT * FROM approval_staff WHERE organization_id=#{org} ORDER BY user_id")
    List<Map<String,Object>> staff(long org);
    @Select("SELECT user_id FROM approval_staff WHERE organization_id=#{org} AND special=1 AND validity='有效'")
    List<Long> specialists(long org);
    @Insert("""
        INSERT INTO approval_person(organization_id,user_id,enabled,special,expires,operator_id)
        VALUES(#{org},#{person},#{enabled},#{special},#{expires},#{actor})
        ON DUPLICATE KEY UPDATE enabled=#{enabled},special=#{special},expires=#{expires},operator_id=#{actor}
        """)
    int configure(long org,long person,boolean enabled,boolean special,java.time.LocalDateTime expires,long actor);

    // 任一有效组织管理员可办；仅规则显式允许时纳入全局管理员。排除申请人。
    @Select("""
        SELECT u.id,COALESCE(NULLIF(u.real_name,''),u.username),
               (m.user_id IS NOT NULL AND g.user_id IS NOT NULL),ur.user_id IS NOT NULL
        FROM builtin_org_role r JOIN organization o ON o.id=#{org} AND o.status=1
        JOIN sys_user u ON u.status=1 AND u.id<>#{creator} AND NOT EXISTS(SELECT 1 FROM global_builtin_assignment st JOIN builtin_global_role sr ON sr.id=st.role_id WHERE st.user_id=u.id AND sr.role_code='STUDENT')
        LEFT JOIN org_builtin_assignment g ON g.user_id=u.id AND g.organization_id=o.id
          AND g.role_id=r.id AND g.status=1 AND (g.expires_at IS NULL OR g.expires_at>NOW())
        LEFT JOIN approval_staff m ON m.user_id=g.user_id AND m.organization_id=g.organization_id AND m.validity='有效'
        LEFT JOIN global_builtin_assignment ur ON #{global} AND ur.role_id=(SELECT id FROM builtin_global_role WHERE role_code='ADMIN') AND ur.user_id=u.id
        WHERE r.role_code='ADMIN' AND (m.user_id IS NOT NULL OR ur.user_id IS NOT NULL)
        ORDER BY u.id FOR SHARE
        """)
    List<Actor> actors(Long org,Long creator,boolean global);

    @Insert("""
        INSERT INTO workflow_instance(kind,stage,submitter_id,host_id,application_id,application_version,rule_id,rule_snapshot,allow_withdraw,allow_global,current_step)
        VALUES('ADMIN','PENDING_APPROVAL',#{h.creatorId},#{h.hostOrganizationId},#{h.id},#{h.revision},#{d.id},#{d.definition},#{r.allowWithdraw},#{r.allowGlobal},1)
        """)
    @Options(useGeneratedKeys=true,keyProperty="flow.id")
    void start(ApplicationMapper.Header h,Definition d,ApprovalRule r,Flow flow);

    @Insert("""
        INSERT INTO workflow_node(kind,instance_id,organization_id,organization_name,node_name,node_sequence,node_status)
        VALUES('ADMIN',#{flow},#{org.id},#{org.name},#{name},#{step},IF(#{step}=1,'PENDING','WAITING'))
        """)
    void node(Long flow,Org org,String name,int step);

    @Insert("""
        INSERT INTO workflow_record(instance_id,approver_id,action)
        SELECT #{flow},#{creator},IF(EXISTS(SELECT 1 FROM wf_admin_flow WHERE application_id=#{app} AND id<>#{flow}),'RESUBMIT','SUBMIT')
        """)
    int submitted(Long flow,Long creator,Long app);

    String ACTIVE="SELECT id,application_version,current_step,allow_withdraw,allow_global FROM wf_admin_flow WHERE application_id=#{id} AND approval_status='PENDING_APPROVAL'";
    @Select(ACTIVE) Flow active(Long id);
    @Select(ACTIVE+" FOR UPDATE") Flow lock(Long id);
    @Select("SELECT id,organization_id,organization_name,node_name,node_sequence,node_status FROM wf_admin_step WHERE instance_id=#{flow} AND node_sequence=#{step}")
    Node step(Long flow,int step);

    @Update("UPDATE wf_admin_step SET node_status=#{status},process_time=NOW() WHERE id=#{id} AND node_status='PENDING'")
    int decide(Long id,String status);
    @Insert("""
        INSERT INTO workflow_record(instance_id,node_id,approver_id,approver_name,action,opinion)
        SELECT (SELECT instance_id FROM wf_admin_step WHERE id=#{node}),#{node},id,COALESCE(NULLIF(real_name,''),username),#{action},#{opinion} FROM sys_user WHERE id=#{user}
        """)
    int log(Long node,Long user,String action,String opinion);
    @Update("UPDATE wf_admin_step SET node_status='PENDING' WHERE id=#{id} AND node_status='WAITING'")
    int activate(Long id);
    @Update("UPDATE workflow_instance SET revision=revision+1,current_step=current_step+1 WHERE kind='ADMIN' AND id=#{id} AND current_step=#{step} AND stage='PENDING_APPROVAL'")
    int next(Long id,int step);
    @Update("UPDATE wf_admin_step SET node_status='CANCELLED' WHERE instance_id=#{id} AND node_status='WAITING'")
    void cancel(Long id);
    @Update("UPDATE workflow_instance SET revision=revision+1,stage=#{status},current_step=NULL,finish_time=NOW() WHERE kind='ADMIN' AND id=#{id} AND stage='PENDING_APPROVAL'")
    int finish(Long id,String status);
    @Update("UPDATE activity_application SET application_status=#{status} WHERE id=#{id} AND revision=#{revision} AND application_status='PENDING_APPROVAL'")
    int finishApplication(Long id,int revision,String status);
    @Update("UPDATE activity_application SET activity_id=#{activity} WHERE id=#{id} AND activity_id IS NULL AND application_status='APPROVED'")
    int linkActivity(Long id,Long activity);

    @Select("""
        SELECT i.application_version version,i.approval_status flowStatus,i.submit_time submitted,
          n.id nodeId,n.node_name nodeName,n.organization_name orgName,n.node_status nodeStatus,
          n.node_sequence step,n.process_time processed,r.approver_name actor,r.action,r.opinion
        FROM wf_admin_flow i JOIN wf_admin_step n ON n.instance_id=i.id
        LEFT JOIN wf_admin_decision r ON r.node_id=n.id
        WHERE i.application_id=#{id} ORDER BY i.application_version DESC,n.node_sequence
        """)
    List<Map<String,Object>> progress(Long id);

    String INBOX_HEAD="SELECT a.id,a.host_organization_id,a.title,a.application_no,a.submit_time,a.revision,a.creator_id,NULL AS total_budget,a.force_participation,o.org_name host_name,u.real_name creator_name,t.type_name,n.node_name node_name,n.organization_name node_org FROM activity_application a JOIN organization o ON o.id=a.host_organization_id JOIN sys_user u ON u.id=a.creator_id LEFT JOIN activity_type t ON t.id=a.activity_type_id ";
    @Select("<script>"+INBOX_HEAD+"""
        JOIN wf_admin_flow i ON i.application_id=a.id AND i.application_version=a.revision
        JOIN wf_admin_step n ON n.instance_id=i.id AND n.node_sequence=i.current_step
        WHERE i.approval_status='PENDING_APPROVAL' AND a.application_status='PENDING_APPROVAL'
          AND n.node_status='PENDING' AND a.creator_id!=#{user}
          AND ((#{global} AND i.allow_global=1) OR n.organization_id=#{current}
            OR EXISTS(SELECT 1 FROM special_grant_active sg WHERE sg.approval_node=n.id AND sg.recipient_org=#{current}))
          <if test="org != null">AND n.organization_id=#{org}</if>
          <if test="type != null">AND a.activity_type_id=#{type}</if>
          <if test="fromDate != null">AND a.submit_time &gt;= #{fromDate}</if>
          <if test="toDate != null">AND a.submit_time &lt; DATE_ADD(#{toDate},INTERVAL 1 DAY)</if>
        ORDER BY a.submit_time,a.id
        </script>
        """)
    List<ApplicationMapper.Header> inbox(Long user,boolean global,Long current,Long org,Long type,
                                         java.time.LocalDate fromDate,java.time.LocalDate toDate);
}
