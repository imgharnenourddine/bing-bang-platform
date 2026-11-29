resource "aws_ecr_repository" "images" {
  for_each             = toset(["backend", "frontend", "flyway"])
  name                 = "${local.name}/${each.key}"
  image_tag_mutability = "IMMUTABLE"
  image_scanning_configuration { scan_on_push = true }
}
resource "aws_db_subnet_group" "postgres" {
  name       = local.name
  subnet_ids = aws_subnet.database[*].id
}
resource "aws_db_instance" "postgres" {
  identifier                  = local.name
  engine                      = "postgres"
  engine_version              = "16"
  instance_class              = "db.t4g.micro"
  allocated_storage           = 20
  storage_encrypted           = true
  db_name                     = "bigbang"
  username                    = "bigbang"
  manage_master_user_password = true
  db_subnet_group_name        = aws_db_subnet_group.postgres.name
  vpc_security_group_ids      = [aws_security_group.database.id]
  publicly_accessible         = false
  backup_retention_period     = 1
  deletion_protection         = true
  skip_final_snapshot         = false
  final_snapshot_identifier   = "bigbang-event-final"
  delete_automated_backups    = true
}
resource "aws_secretsmanager_secret" "admin" {
  name                    = "${local.name}/bootstrap-admin"
  recovery_window_in_days = 7
}
resource "aws_cloudwatch_log_group" "event" {
  name              = "/ecs/${local.name}"
  retention_in_days = 7
}
