package com.example.docapproval.repo;

import com.example.docapproval.domain.ApprovalRule;
import com.example.docapproval.domain.Role;
import com.example.docapproval.domain.User;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

public interface UserMapper {

    String USER = "SELECT u.id, u.username, u.full_name, u.role, u.department_id, d.name AS department_name, "
            + "u.password_hash FROM app_user u JOIN department d ON d.id = u.department_id ";

    @Select(USER + "WHERE u.username = #{username}")
    User findByUsername(String username);

    @Select(USER + "ORDER BY u.id")
    List<User> findAll();

    @Update("UPDATE app_user SET password_hash = #{hash} WHERE id = #{id} AND password_hash IS NULL")
    void setPasswordIfMissing(@Param("id") long id, @Param("hash") String hash);

    @Select("SELECT COUNT(*) FROM app_user WHERE role = #{role} AND id <> #{excluding} "
            + "AND (#{departmentId} IS NULL OR department_id = #{departmentId})")
    int countApprovers(@Param("role") Role role, @Param("departmentId") Long departmentId,
                       @Param("excluding") long excluding);

    @Select("SELECT step_order, role, min_amount FROM approval_rule ORDER BY step_order")
    List<ApprovalRule> approvalRules();
}
