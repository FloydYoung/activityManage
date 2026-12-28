CREATE TABLE IF NOT EXISTS special_grant (
 id BIGINT PRIMARY KEY AUTO_INCREMENT,
 issuer_org BIGINT NOT NULL, recipient_org BIGINT NOT NULL,
 kind VARCHAR(32) NOT NULL, activity_id BIGINT, approval_node BIGINT, acceptance_record BIGINT,
 starts DATETIME NOT NULL, ends DATETIME NOT NULL, reason VARCHAR(500) NOT NULL,
 issued_by BIGINT NOT NULL, created DATETIME DEFAULT CURRENT_TIMESTAMP,
 revoked DATETIME, revoked_by BIGINT, reminded TINYINT NOT NULL DEFAULT 0,
 CHECK(issuer_org<>recipient_org AND starts<ends),
 CHECK((kind='APPROVAL_HANDLE' AND approval_node IS NOT NULL AND activity_id IS NULL AND acceptance_record IS NULL)
 OR (kind='ACCEPTANCE_HANDLE' AND acceptance_record IS NOT NULL AND activity_id IS NOT NULL AND approval_node IS NULL)
 OR (kind IN ('ACTIVITY_VIEW','ACTIVITY_COLLABORATE','EXECUTION_MANAGE') AND activity_id IS NOT NULL AND approval_node IS NULL AND acceptance_record IS NULL)),
 INDEX idx_recipient(recipient_org,kind,revoked,ends), INDEX idx_expiry(reminded,revoked,ends),
 FOREIGN KEY(issuer_org) REFERENCES organization(id), FOREIGN KEY(recipient_org) REFERENCES organization(id),
 FOREIGN KEY(activity_id) REFERENCES activity(id), FOREIGN KEY(approval_node) REFERENCES activity_approval_node(id),
 FOREIGN KEY(acceptance_record) REFERENCES activity_execution_record(id),
 FOREIGN KEY(issued_by) REFERENCES sys_user(id), FOREIGN KEY(revoked_by) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS special_grant_log (
 id BIGINT PRIMARY KEY AUTO_INCREMENT, grant_id BIGINT NOT NULL, actor BIGINT NOT NULL,
 operation VARCHAR(64) NOT NULL, starts DATETIME NOT NULL, ends DATETIME NOT NULL,
 created DATETIME DEFAULT CURRENT_TIMESTAMP,
 FOREIGN KEY(grant_id) REFERENCES special_grant(id), FOREIGN KEY(actor) REFERENCES sys_user(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE OR REPLACE SQL SECURITY INVOKER VIEW special_grant_active AS
 SELECT g.* FROM special_grant g
 JOIN organization src ON src.id=g.issuer_org AND src.status=1
 JOIN organization dst ON dst.id=g.recipient_org AND dst.status=1
 WHERE g.revoked IS NULL AND NOW()>=g.starts AND NOW()<g.ends
 AND (EXISTS(SELECT 1 FROM activity_approval_node n JOIN activity_approval_instance i ON i.id=n.instance_id
 JOIN activity_application p ON p.id=i.application_id AND p.revision=i.application_version
 WHERE n.id=g.approval_node AND n.organization_id=g.issuer_org AND n.node_sequence=i.current_step
 AND n.node_status='PENDING' AND i.approval_status='PENDING_APPROVAL' AND p.application_status='PENDING_APPROVAL')
 OR EXISTS(SELECT 1 FROM activity a JOIN activity_organization h ON h.activity_id=a.id AND h.organization_role='HOST'
 JOIN organization host ON host.id=h.organization_id AND host.status=1
 WHERE a.id=g.activity_id AND a.status IN (2,3,4) AND (
 (g.acceptance_record IS NOT NULL AND EXISTS(SELECT 1 FROM activity_execution_record e WHERE e.id=g.acceptance_record
 AND e.activity_id=a.id AND e.stage='PENDING' AND e.reviewer_org=g.issuer_org
 AND NOT EXISTS(SELECT 1 FROM activity_execution_record newer WHERE newer.activity_id=a.id AND newer.revision>e.revision)))
 OR (g.acceptance_record IS NULL AND h.organization_id=g.issuer_org AND (g.kind<>'ACTIVITY_COLLABORATE'
 OR EXISTS(SELECT 1 FROM activity_organization l WHERE l.activity_id=a.id AND l.organization_role='UNDERTAKING' AND l.organization_id=g.recipient_org))))));
