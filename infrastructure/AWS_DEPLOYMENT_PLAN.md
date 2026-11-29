# Proposed AWS deployment for THE BIG BANG

Status: preparation only. No THE BIG BANG AWS resources have been created by this plan.

## Isolation from UNIVMAR

The UNIVMAR project uses Terraform with S3 state, ECS Fargate, ECR, an HTTPS ALB, private RDS PostgreSQL, Secrets Manager and CloudWatch. Those patterns are useful references, but its Terraform backend key, resource names, service discovery, secrets, domain and GitHub OIDC trust are specific to UNIVMAR. Do not copy its state, credentials, application secrets, JWT configuration or production resource identifiers. Use a separate THE BIG BANG Terraform state and resource namespace, with state encryption and locking, so neither deployment can modify the other.

## Application-specific design

- Build separate versioned backend, frontend and Flyway images and store them in project-specific ECR repositories.
- Use one ECS Fargate application task containing the Spring Boot backend and Nginx frontend. Route HTTPS through an ALB to Nginx; proxy `/api` and `/ws` to the backend over the task's localhost interface. Adapt the Nginx upstream for ECS without breaking Compose's `backend` hostname. Preserve WebSocket upgrades and forwarded headers.
- Keep exactly one active backend task: the STOMP simple broker is local and has no cross-instance coordination. ECS deployment settings must prevent old and new backend tasks from overlapping. This entails deployment downtime and WebSocket reconnects.
- Place encrypted PostgreSQL in private subnets, accessible only to the application and migration tasks. Supply connection credentials through Secrets Manager; do not put secret values in Terraform state, images, Git or logs. Deliver bootstrap administrator credentials separately and remove them from the service configuration after initial setup.
- Run the immutable Flyway migrations as a separate, one-off ECS task and verify its successful exit before starting a compatible application version. Preserve the database and coordinate migration order. Protect backups and test restoration before real event data is used.
- Configure HTTPS with an ACM certificate in the target region, a verified domain and matching WebSocket allowed origins. Use secure session cookies, readiness checks, least-privilege IAM and CloudWatch logs.
- Do not assume the UNIVMAR GitHub OIDC role trusts this repository. Any later CI/CD integration requires its own narrowly scoped trust and separate deployment controls.

## Decisions and validation needed

1. Confirm the AWS account and region, available domain/DNS/certificate, and acceptable recurring costs for ALB, ECS, RDS, logs and storage.
2. Confirm a separate encrypted and locked Terraform state location and the bootstrap administrator secret delivery method.
3. Validate the local Compose stack, Java 21 build, migrations, authenticated HTTP and multi-client STOMP flows against disposable PostgreSQL before treating deployment as ready.
4. Create and review a concrete Terraform plan, image and migration sequence; then provision the approved resources, run the migration, deploy and test HTTPS/WSS and authorization. Do not claim production readiness until critical validation passes.
