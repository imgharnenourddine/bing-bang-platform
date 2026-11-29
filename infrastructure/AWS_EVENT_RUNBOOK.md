# THE BIG BANG AWS event deployment

**Decommissioned on 2026-11-29:** the event AWS infrastructure, database, automated backups, certificates, images, secrets and Terraform state bucket were deleted at the owner's request, with no final snapshot. The deployment notes below are historical; the referenced resources and login are no longer available. Hostinger DNS records must be removed separately.

Account `089496390808`, application region `eu-west-3`; CloudFront ACM certificate is in `us-east-1`. This environment is separate from UNIVMAR. The S3 state bucket is encrypted, versioned, blocks public access and uses Terraform S3 locking. Keep the bootstrap state in `terraform/state/terraform.tfstate` safe: it manages the state bucket itself. The event and certificate states are in S3.

## Current status

- The event is live at `https://bigbang.edder.studio`, using a regional ACM certificate and the ALB directly. `bigbang.edder.studio` and `origin-bigbang.edder.studio` point to the event ALB. Port 80 redirects to HTTPS.
- RDS PostgreSQL, private ECR repositories, ECS and an HTTPS ALB have been provisioned. Billing has started.
- Flyway completed, and the current local quiz and prize settings were imported into the new database. The quiz starts in draft and prize stock starts at its initial amount. Participant, quiz-answer, draw and award history were not copied.
- The application ECS task is running and its ALB target is healthy. This is a readiness check, not an end-to-end public test.
- AWS rejected CloudFront creation with `AccessDenied: Your account must be verified before you can add new CloudFront resources` (request ID `eec09b4f-87df-4942-be7c-7bcbcc476d70`). The direct ALB route does not require waiting for CloudFront verification.
- Verified public HTTPS, CSRF, administrator login and session, and an authenticated WebSocket/STOMP connection. Browser UI and a real participant registration have not been tested against the public deployment.
- The application uses one ECS task because the STOMP broker is in memory. Deployments intentionally stop the old task before starting another; brief downtime is expected.

## Administrator login

The username is `admin`. The generated password is in AWS Secrets Manager, Paris region, secret `bigbang-event/bootstrap-admin`, JSON key `password`. Retrieve it privately through the AWS console. Never commit or send it in a support request. The login page is `https://bigbang.edder.studio/admin/login`.

## After AWS verifies the account

CloudFront is optional after the event. If introduced, set `enable_cloudfront = true`, review the Terraform plan, then change the Hostinger `bigbang` CNAME to the CloudFront domain after creation. Restrict the ALB security group to the CloudFront managed prefix list and use an origin protection mechanism before routing through CloudFront. Keep both ACM validation records and the `origin-bigbang` CNAME. Test HTTPS, admin login, participant registration, WebSockets and live quiz with multiple clients before the event.

## Operations

To remove a single participant without quiz, draw or prize history, run `python3 scripts/delete-participant-aws.py 62` from the project root, replacing `62` with their number. It checks the AWS account, refuses to run during an active quiz or when linked history exists, deletes that participant and their registration session in one transaction, and verifies the result. It does not reset participant numbering. Refresh open admin screens after deletion.

The images tagged `event` and `seed` are immutable. For updates, use new image tags and update the Terraform task definition; never run overlapping backend tasks. Run migrations as a separate Fargate task before starting code that needs them. `scripts/aws-run-event-task.py migration` checks the task exit status; the `seed` task is only for the initial empty database and refuses to overwrite existing quiz or prize data. The seed image contains quiz answers and must remain private.

RDS deletion protection is enabled and a final snapshot is configured. At the end of the event, explicitly decide whether to export or retain event data before removing resources. Simply stopping the ECS task will not stop charges for the load balancer, RDS, storage, Secrets Manager and other retained resources. Preserve the state bucket until all managed resources are accounted for.
