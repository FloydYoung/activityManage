package com.xingong.activitymanage.activity.application;

import org.apache.ibatis.annotations.*;
import java.math.BigDecimal;
import java.util.*;
import static com.xingong.activitymanage.activity.application.ApplicationForm.Budget;

@Mapper
public interface ApplicationMapper {
    // 班级只沿有效的学籍链定位；系可用时其上级学院和学校也必须启用。
    @Select("""
        WITH allowed AS (
          SELECT o.id,o.org_type,
            CASE WHEN o.org_type='DEPARTMENT' THEN CONCAT(p.org_name,' / ',o.org_name)
                 ELSE o.org_name END AS label
          FROM organization o
          LEFT JOIN organization p ON p.id=o.parent_id AND p.status=1
          LEFT JOIN organization s ON s.id=p.parent_id AND s.status=1
          WHERE o.status=1 AND (#{global} OR o.id=#{host} OR p.id=#{host} OR s.id=#{host})
            AND ((o.org_type='SCHOOL' AND o.parent_id IS NULL)
              OR (o.org_type='COLLEGE' AND p.org_type='SCHOOL')
              OR (o.org_type='DEPARTMENT' AND p.org_type='COLLEGE' AND s.org_type='SCHOOL'))
        )
        SELECT org_type AS scope_type,id AS organization_id,NULL AS class_id,label AS name FROM allowed
        UNION ALL
        SELECT 'CLASS',o.id,c.id,CONCAT_WS(' / ',o.label,m.major_name,g.grade_name,c.class_name)
        FROM allowed o JOIN major m ON m.organization_id=o.id
        JOIN grade g ON g.major_id=m.id JOIN student_class c ON c.grade_id=g.id
        WHERE o.org_type IN ('COLLEGE','DEPARTMENT')
        """)
    List<ApplicationForm.Target> targets(@Param("host") Long host,@Param("global") boolean global);

    @Update("UPDATE activity_application SET force_participation=#{forced} WHERE id=#{id} AND application_status='DRAFT'")
    void setParticipation(@Param("id") Long id,@Param("forced") boolean forced);

    @Delete("DELETE FROM activity_application_participation_scope WHERE application_id=#{id}")
    void clearScopes(Long id);

    @Insert("""
        <script>INSERT INTO activity_application_participation_scope
        (application_id,scope_type,organization_id,class_id,organization_name_snapshot) VALUES
        <foreach collection="rows" item="r" separator=",">
          (#{id},#{r.scopeType},#{r.organizationId},#{r.classId},#{r.name})
        </foreach></script>
        """)
    void saveScopes(@Param("id") Long id,@Param("rows") List<ApplicationForm.Target> rows);

    @Insert("""
        <script>INSERT INTO activity_participation_scope
        (activity_id,scope_type,organization_id,class_id,organization_name_snapshot) VALUES
        <foreach collection="rows" item="r" separator=",">
          (#{id},#{r.scopeType},#{r.organizationId},#{r.classId},#{r.name})
        </foreach></script>
        """)
    int publishScopes(@Param("id") Long id,@Param("rows") List<ApplicationForm.Target> rows);

    class Header {
        public boolean forceParticipation;
        public Long id, hostOrganizationId, creatorId, activityId, activityTypeId;
        public String nodeName, nodeOrg;
        public int revision;
        public String applicationNo, title, applicationStatus, hostType, hostName, creatorName, typeName;
        @com.fasterxml.jackson.annotation.JsonFormat(shape=com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING)
        public BigDecimal totalBudget;
        public java.time.LocalDateTime submitTime, updateTime;
    }

    String HEAD = """
        SELECT a.id,a.activity_id,a.host_organization_id,a.creator_id,a.application_no,a.title,a.application_status,
               a.total_budget,a.revision,a.force_participation,a.submit_time,a.update_time,a.activity_type_id,o.org_type host_type,o.org_name host_name,u.real_name creator_name,
               t.type_name
        FROM activity_application a JOIN organization o ON o.id=a.host_organization_id
        JOIN sys_user u ON u.id=a.creator_id LEFT JOIN activity_type t ON t.id=a.activity_type_id
        """;

    @Select(HEAD + " WHERE a.id=#{id}")
    Header find(Long id);

    @Select("SELECT id FROM activity_application WHERE id=#{id} FOR UPDATE")
    Long lock(Long id);

    @Select("<script>" + HEAD + """
        <where>
          <if test="creator != null">AND a.creator_id=#{creator}</if>
          <if test="scope != null">
            <choose><when test="scope.size > 0">AND a.host_organization_id IN
              <foreach collection="scope" item="org" open="(" separator="," close=")">#{org}</foreach>
            </when><otherwise>AND 1=0</otherwise></choose>
          </if>
          <if test="status != null and status != ''">AND a.application_status=#{status}</if>
        </where> ORDER BY a.id DESC LIMIT #{offset},21
        </script>
        """)
    List<Header> list(@Param("creator") Long creator, @Param("scope") Set<Long> scope,
                      @Param("status") String status, @Param("offset") long offset);

    @Insert("""
        INSERT INTO activity_application(application_no,creator_id,total_budget,attendance_mode,force_participation,
            title,
            activity_type_id,
            host_organization_id,
            activity_location,
            expected_participant_count,
            preparation_start_time,
            preparation_end_time,
            estimated_start_time,
            estimated_end_time,
            completion_time)
        VALUES(#{h.applicationNo},#{h.creatorId},#{h.totalBudget},#{f.attendanceMode},#{f.forceParticipation},
            #{f.title},
            #{f.activityTypeId},
            #{f.hostOrganizationId},
            #{f.location},
            #{f.participants},
            #{f.preparationStart},
            #{f.preparationEnd},
            #{f.startTime},
            #{f.endTime},
            #{f.completionTime})
        """)
    @Options(useGeneratedKeys=true,keyProperty="h.id")
    void create(@Param("h") Header h,@Param("f") ApplicationForm f);

    @Update("""
        UPDATE activity_application SET total_budget=#{h.totalBudget},attendance_mode=#{f.attendanceMode},force_participation=#{f.forceParticipation},
            title=#{f.title},
            activity_type_id=#{f.activityTypeId},
            host_organization_id=#{f.hostOrganizationId},
            activity_location=#{f.location},
            expected_participant_count=#{f.participants},
            preparation_start_time=#{f.preparationStart},
            preparation_end_time=#{f.preparationEnd},
            estimated_start_time=#{f.startTime},
            estimated_end_time=#{f.endTime},
            completion_time=#{f.completionTime}
        WHERE id=#{h.id}
        """)
    void edit(@Param("h") Header h,@Param("f") ApplicationForm f);

    @Update("""
        UPDATE activity_application SET application_status=#{status},revision=revision+1,
        submit_time=IF(#{status}='PENDING_APPROVAL',CURRENT_TIMESTAMP,NULL) WHERE id=#{id}
        """)
    void advance(@Param("id") Long id,@Param("status") String status);

    @Delete("DELETE FROM activity_application_undertaking WHERE application_id=#{id}")
    void clearOrganizations(Long id);
    @Insert("INSERT INTO activity_application_undertaking VALUES(#{id},#{org})")
    void link(@Param("id") Long id,@Param("org") Long org);

    @Delete("DELETE FROM activity_application_budget WHERE application_id=#{id}")
    void clearBudget(Long id);
    @Insert("""
        INSERT INTO activity_application_budget(application_id,budget_item,quantity,unit,unit_price,purpose,remark)
        VALUES(#{id},#{b.item},#{b.quantity},#{b.unit},#{b.unitPrice},#{b.purpose},#{b.remark})
        """)
    void budget(@Param("id") Long id,@Param("b") Budget b);

    @Insert("""
        INSERT INTO activity_application_history(application_id,revision,operator_id,operation,application_status,snapshot)
        VALUES(#{h.id},#{h.revision},#{user},#{action},#{h.applicationStatus},#{snapshot})
        """)
    void log(@Param("h") Header h,@Param("user") Long user,@Param("action") String action,@Param("snapshot") String snapshot);

    @Select("SELECT CAST(snapshot AS CHAR CHARACTER SET utf8mb4) FROM activity_application_history WHERE application_id=#{id} AND revision=#{revision}")
    String snapshot(@Param("id") Long id,@Param("revision") int revision);

    @Select("""
        SELECT h.revision,h.operation,h.application_status status,u.real_name operatorName,h.create_time createTime
        FROM activity_application_history h JOIN sys_user u ON u.id=h.operator_id
        WHERE h.application_id=#{id} ORDER BY revision DESC
        """)
    List<Map<String,Object>> history(Long id);

    @Insert("INSERT INTO activity_application_attachment(application_id,file_id,category) VALUES(#{id},#{file},#{category})")
    void attach(@Param("id") Long id,@Param("file") Long file,@Param("category") String category);

    @Update("UPDATE activity_application_attachment SET active=0 WHERE application_id=#{id} AND file_id=#{file} AND active=1")
    int detach(@Param("id") Long id,@Param("file") Long file);

    record Attachment(Long fileId,String name,String category) {}
    @Select("""
        SELECT f.id,f.original_name,a.category FROM activity_application_attachment a
        JOIN sys_file f ON f.id=a.file_id WHERE a.application_id=#{id} AND active=1 ORDER BY f.id
        """)
    List<Attachment> files(Long id);

    @Select("SELECT real_name FROM sys_user WHERE id=#{id}")
    String person(Long id);

    @Select("SELECT org_name FROM organization WHERE id=#{id}")
    String organization(Long id);
}
