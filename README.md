# Document approval and printing

A purchase-request system for a made-up company, Harbor & Finch Co. A request moves from
**draft** to **submitted** to **approved** (or rejected and returned to its author) to **printed**.
Every step is audited, and every official printout is numbered.

Java 21 · Spring Boot 3.5 (Spring MVC, Security) · MyBatis · MySQL 8 · Thymeleaf · jQuery ·
Bootstrap 5 · JasperReports 6 · QZ Tray

![Dashboard of a department manager](docs/images/dashboard.png)

## What it does

- **Role-based approval chain.** The total decides which steps are needed: the department manager
  always, Finance from 1,000, the Director from 10,000. The rules are data (`approval_rule`).
- **Reject and return.** A rejection needs a reason. The requester corrects and resubmits, which
  starts a new round and keeps the earlier one on record.
- **Separation of duties.** Nobody approves their own request.
- **Audit trail.** Who did what, when, and the status before and after.
- **Printable document** (JasperReports) with repeating column headers, "Page n of m", approvals and
  a signature block.
- **Watermarks.** `DRAFT` on unapproved previews, `PREVIEW ONLY` on approved previews,
  `REPRINT #n` on reprints. The original is clean.
- **Reprint counter.** The first official copy is the original; later ones are numbered and need a
  reason.
- **Direct printing through [QZ Tray](https://qz.io)**, with PDF download as the fallback.

| Approval | Printing and audit trail |
|---|---|
| ![Finance deciding on a request](docs/images/approval.png) | ![Reprint panel, copy history and audit trail](docs/images/print-and-audit.png) |

| Request form | Audit log (auditor) |
|---|---|
| ![Editing a draft](docs/images/request-form.png) | ![Audit log](docs/images/audit-log.png) |

### The printed document

A three-page request, issued as its first reprint ([sample PDF](docs/sample-reprint.pdf)), and a
draft preview:

| Page 1 | Page 3 | Draft preview |
|---|---|---|
| ![Page 1](docs/images/pdf-reprint-p1.png) | ![Page 3](docs/images/pdf-reprint-p3.png) | ![Draft](docs/images/pdf-draft-p1.png) |

## Setup

You need JDK 21 and a MySQL 8 installation (the server programs, not a running server). The scripts
look in `/usr/local/mysql`, then on `PATH`; set `MYSQL_HOME` if yours is elsewhere. They are POSIX
shell scripts, written and tried on macOS.

```bash
./scripts/setup.sh
```

```bash
./scripts/run.sh
```

Then open <http://127.0.0.1:8094>.

`setup.sh` creates a private MySQL server for this project only (data in `.localdb/`, listening on
`127.0.0.1:3314`), so your own databases are not touched. It generates random passwords into `.env`,
which git ignores. No password is stored in the repository.

Sign in with any user below. The password is `DEMO_PASSWORD` in `.env`.

| User | Role | Department |
|---|---|---|
| `ana` | Employee | Operations |
| `ben`, `bea` | Department manager | Operations |
| `carlo` | Employee | Engineering |
| `dina` | Department manager | Engineering |
| `fe` | Finance | Finance |
| `gio` | Director | Executive Office |
| `admin` | Auditor (read only) | Executive Office |

Sample requests in several states are created on first start (`DEMO_DATA=false` turns that off).

To stop the database afterwards:

```bash
./scripts/db.sh stop
```

To start over, stop it and delete `.localdb` and `.env`.

**Using your own MySQL server instead:** run `db/schema.sql` and then `db/seed.sql` on an empty
database, set `DB_URL`, `DB_USER`, `DB_PASSWORD` and `DEMO_PASSWORD`, and start with
`./mvnw spring-boot:run`. `scripts/common.sh` shows the narrow grants the application user needs.

## Printing with QZ Tray

1. Install and start QZ Tray.
2. Open an approved request as its requester, `fe` or `admin`.
3. **Connect QZ Tray**, allow the request in QZ Tray's prompt, choose a printer, **Print directly**.

Without QZ Tray, use **Download PDF**.

Unsigned requests make QZ Tray ask for permission each time. `./scripts/qz-cert.sh` creates a local
self-signed key pair (in `.qz/`, ignored by git); `run.sh` then signs requests on the server, so the
private key never reaches the browser. QZ Tray still treats a self-signed certificate as untrusted
until you tell it otherwise; see QZ's signing documentation.

## Tests

```bash
./mvnw test
```

runs against in-memory H2. To run the same suite against MySQL, in a throwaway database on the
project's private server:

```bash
./scripts/test-mysql.sh
```

The tests cover the workflow transitions, who may see, approve and print, copy numbering (including
eight simultaneous prints), two managers deciding at the same instant, page breaks, labels,
watermarks, font embedding, CSRF and the screens. One test runs on MySQL only: it checks that the
application's database user cannot alter the audit trail or print history.

## Database design

```mermaid
erDiagram
    department ||--o{ app_user : has
    app_user ||--o{ purchase_request : raises
    purchase_request ||--|{ request_item : lists
    purchase_request ||--o{ request_step : "needs approval"
    purchase_request ||--o{ print_job : "was issued as"
    purchase_request ||--o{ audit_event : records
    approval_rule }o..o{ request_step : "copied into"
```

| Table | Holds |
|---|---|
| `purchase_request` | Header, status, total, `round_no`, `print_count`, `version` |
| `request_item` | Line items |
| `approval_rule` | Which role approves, in what order, from what amount |
| `request_step` | The chain for one submission round, and each decision |
| `print_job` | One row per official copy; `(request_id, copy_no)` is unique |
| `audit_event` | Append-only history |

Scripts: [`db/schema.sql`](db/schema.sql), [`db/seed.sql`](db/seed.sql).

## Key decisions

- **One lock per request.** Every change starts with `SELECT … FOR UPDATE` on the request row, under
  `READ COMMITTED`, so concurrent actions on one request run one after another.
- **Stale pages are refused.** Forms carry the `version` they were loaded with. If someone else acted
  in between, you get a 409 message instead of approving something you have not seen.
- **A second guard on decisions.** A step is updated only `WHERE status = 'PENDING'`.
- **The chain is copied at submission.** Changing the rules does not alter requests in flight.
- **Copies are numbered on the server, in the same transaction that renders the PDF.** If rendering
  fails, no number is used.
- **QZ Tray is connected before a copy is issued**, so an unavailable QZ Tray does not use a number.
- **History is protected by database grants**, not only by application code.
- **Previews are free and unmistakable.** They are never counted and always watermarked.
- **Hidden requests answer 404**, so their existence is not revealed.

## Limitations

- The server cannot know whether paper came out. A copy counts once it is **issued**: if the printer
  jams or a download is lost, the next one is a reprint. The page offers to save that same copy again
  until you leave it.
- A downloaded PDF can be printed any number of times. The counter tracks copies issued by the
  system, not photocopies.
- One role per user; no delegation, absence cover, email notifications or attachments.
- Users, departments and approval rules are managed in the database; there is no admin screen.
- Lists are filtered in the application and are not paged, which suits demo volumes only.
- No sign-in throttling, and the app listens on plain HTTP on localhost. A deployment would need
  TLS and rate limiting.
- With signing enabled, any signed-in user can ask the server to sign a QZ Tray request.
- QZ Tray direct printing has been tried with a stand-in for the QZ library only, **not with a
  running QZ Tray or a real printer**.

## Third-party code

`src/main/resources/static/vendor/qz-tray.js` is the unmodified QZ Tray JavaScript client 2.2.6,
© QZ Industries, LGPL-2.1. Other libraries come from Maven Central under their own licences.
