package com.example.docapproval.domain;

public record User(Long id, String username, String fullName, Role role, Long departmentId,
                   String departmentName, String passwordHash) {
}
