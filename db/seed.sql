-- Reference data and made-up demo users. No passwords here: the application sets every
-- empty password_hash at startup from the DEMO_PASSWORD environment variable.

INSERT INTO department (id, code, name) VALUES
    (1, 'OPS', 'Operations'),
    (2, 'ENG', 'Engineering'),
    (3, 'FIN', 'Finance'),
    (4, 'EXE', 'Executive Office');

INSERT INTO app_user (id, username, full_name, role, department_id) VALUES
    (1, 'ana',   'Ana Villareal',  'EMPLOYEE', 1),
    (2, 'ben',   'Ben Okafor',     'MANAGER',  1),
    (3, 'bea',   'Bea Lindqvist',  'MANAGER',  1),
    (4, 'carlo', 'Carlo Mendes',   'EMPLOYEE', 2),
    (5, 'dina',  'Dina Haddad',    'MANAGER',  2),
    (6, 'fe',    'Fe Nakamura',    'FINANCE',  3),
    (7, 'gio',   'Gio Alvarez',    'DIRECTOR', 4),
    (8, 'admin', 'Sam Whitfield',  'ADMIN',    4);

INSERT INTO approval_rule (step_order, role, min_amount) VALUES
    (1, 'MANAGER',  0),
    (2, 'FINANCE',  1000),
    (3, 'DIRECTOR', 10000);
