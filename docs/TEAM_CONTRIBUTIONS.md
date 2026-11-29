# Team Coordination & Code Management

> **Fill this in with your real information before the review.**
> Evidence must come from your actual GitHub repository (commit history,
> branches, pull requests). Do not describe anything you did not do.

## Repository
- GitHub URL: `<paste link>`
- Default branch: `main` (protected - changes arrive through pull requests)

## Task allocation

| Member | Module / responsibility | Main files | Issue / task links |
|---|---|---|---|
| `<name>` | Auth Service (register, login, JWT) | `auth-service/` | `<link>` |
| `<name>` | Application Service | `application-service/` | `<link>` |
| `<name>` | Certificate + Verification Service | `certificate-service/`, `verification-service/` | `<link>` |
| `<name>` | Gateway, Eureka, security config | `api-gateway/`, `eureka-server/` | `<link>` |

## Branching workflow (recommended)
- `main` - always runnable.
- `feature/<module>-<short-description>` - e.g. `feature/certificate-put-delete`.
- `fix/<short-description>` - bug fixes.
- Open a pull request into `main`; at least one teammate reviews before merging.

## Commit message convention
`<type>(<module>): <what changed>` - e.g.
- `feat(certificate): add PUT and DELETE endpoints`
- `fix(verification): return 503 when certificate service is down`
- `docs: add README and API table`

## Evidence checklist for the review
- [ ] Commit history showing every member's commits (`git shortlog -sn`)
- [ ] Screenshot of branches and merged pull requests
- [ ] At least one example of a resolved merge conflict (only if it really happened)
- [ ] Task board / issue list screenshot
