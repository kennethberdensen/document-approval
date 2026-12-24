package com.example.docapproval.repo;

import com.example.docapproval.domain.AuditEvent;
import com.example.docapproval.domain.Item;
import com.example.docapproval.domain.PrintJob;
import com.example.docapproval.domain.PurchaseRequest;
import com.example.docapproval.domain.Step;
import com.example.docapproval.domain.StepStatus;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

public interface RequestMapper {

    String REQUEST = "SELECT r.id, r.request_no, r.title, r.justification, r.requester_id, "
            + "u.full_name AS requester_name, r.department_id, d.name AS department_name, r.status, "
            + "r.total_amount, r.round_no, r.print_count, r.version, r.created_at, r.updated_at "
            + "FROM purchase_request r JOIN app_user u ON u.id = r.requester_id "
            + "JOIN department d ON d.id = r.department_id ";

    String STEP = "SELECT s.id, s.request_id, s.round_no, s.step_order, s.role, s.status, s.decided_by, "
            + "u.full_name AS decided_by_name, s.decided_at, s.remarks "
            + "FROM request_step s LEFT JOIN app_user u ON u.id = s.decided_by ";

    String AUDIT = "SELECT a.id, a.request_id, r.request_no, a.actor_id, u.full_name AS actor_name, a.action, "
            + "a.from_status, a.to_status, a.detail, a.occurred_at FROM audit_event a "
            + "JOIN app_user u ON u.id = a.actor_id JOIN purchase_request r ON r.id = a.request_id ";

    @Select(REQUEST + "WHERE r.id = #{id}")
    PurchaseRequest find(long id);

    /** Row lock that serialises every state change on one request. Call it first in the transaction. */
    @Select("SELECT id FROM purchase_request WHERE id = #{id} FOR UPDATE")
    Long lock(long id);

    @Select(REQUEST + "ORDER BY r.updated_at DESC, r.id DESC")
    List<PurchaseRequest> findAll();

    @Insert("INSERT INTO purchase_request (title, justification, requester_id, department_id, status, "
            + "total_amount, created_at, updated_at) VALUES (#{title}, #{justification}, #{requesterId}, "
            + "#{departmentId}, #{status}, #{totalAmount}, #{createdAt}, #{updatedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insert(PurchaseRequest request);

    @Update("UPDATE purchase_request SET request_no = #{requestNo}, title = #{title}, "
            + "justification = #{justification}, status = #{status}, total_amount = #{totalAmount}, "
            + "round_no = #{roundNo}, print_count = #{printCount}, version = #{version} + 1, "
            + "updated_at = #{updatedAt} WHERE id = #{id}")
    void update(PurchaseRequest request);

    @Delete("DELETE FROM request_item WHERE request_id = #{requestId}")
    void deleteItems(long requestId);

    @Insert("INSERT INTO request_item (request_id, line_no, description, quantity, unit, unit_price) VALUES "
            + "(#{requestId}, #{item.lineNo}, #{item.description}, #{item.quantity}, #{item.unit}, #{item.unitPrice})")
    void insertItem(@Param("requestId") long requestId, @Param("item") Item item);

    @Select("SELECT line_no, description, quantity, unit, unit_price FROM request_item "
            + "WHERE request_id = #{requestId} ORDER BY line_no")
    List<Item> items(long requestId);

    @Insert("INSERT INTO request_step (request_id, round_no, step_order, role, status) VALUES "
            + "(#{requestId}, #{roundNo}, #{stepOrder}, #{role}, 'PENDING')")
    void insertStep(@Param("requestId") long requestId, @Param("roundNo") int roundNo,
                    @Param("stepOrder") int stepOrder, @Param("role") com.example.docapproval.domain.Role role);

    @Select(STEP + "WHERE s.request_id = #{requestId} ORDER BY s.round_no, s.step_order")
    List<Step> steps(long requestId);

    @Update("UPDATE request_step SET status = #{status}, decided_by = #{userId}, decided_at = #{at}, "
            + "remarks = #{remarks} WHERE id = #{stepId} AND status = 'PENDING'")
    int decideStep(@Param("stepId") long stepId, @Param("status") StepStatus status, @Param("userId") long userId,
                   @Param("at") LocalDateTime at, @Param("remarks") String remarks);

    @Update("UPDATE request_step SET status = 'CANCELLED' WHERE request_id = #{requestId} AND status = 'PENDING'")
    void cancelPendingSteps(long requestId);

    @Insert("INSERT INTO print_job (request_id, copy_no, printed_by, printed_at, method, printer_name, reason) "
            + "VALUES (#{requestId}, #{copyNo}, #{printedBy}, #{printedAt}, #{method}, #{printerName}, #{reason})")
    void insertPrintJob(@Param("requestId") long requestId, @Param("copyNo") int copyNo,
                        @Param("printedBy") long printedBy, @Param("printedAt") LocalDateTime printedAt,
                        @Param("method") com.example.docapproval.domain.PrintMethod method,
                        @Param("printerName") String printerName, @Param("reason") String reason);

    @Select("SELECT p.id, p.request_id, p.copy_no, p.printed_by, u.full_name AS printed_by_name, p.printed_at, "
            + "p.method, p.printer_name, p.reason FROM print_job p JOIN app_user u ON u.id = p.printed_by "
            + "WHERE p.request_id = #{requestId} ORDER BY p.copy_no")
    List<PrintJob> printJobs(long requestId);

    @Insert("INSERT INTO audit_event (request_id, actor_id, action, from_status, to_status, detail, occurred_at) "
            + "VALUES (#{requestId}, #{actorId}, #{action}, #{from}, #{to}, #{detail}, #{at})")
    void insertAudit(@Param("requestId") long requestId, @Param("actorId") long actorId,
                     @Param("action") String action, @Param("from") com.example.docapproval.domain.Status from,
                     @Param("to") com.example.docapproval.domain.Status to, @Param("detail") String detail,
                     @Param("at") LocalDateTime at);

    @Select(AUDIT + "WHERE a.request_id = #{requestId} ORDER BY a.id")
    List<AuditEvent> audit(long requestId);

    @Select(AUDIT + "ORDER BY a.id DESC LIMIT #{limit}")
    List<AuditEvent> recentAudit(int limit);
}
