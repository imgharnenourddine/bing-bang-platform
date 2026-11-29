data "aws_iam_policy_document" "ecs_assume" {
  statement {
    actions = ["sts:AssumeRole"]
    principals {
      type        = "Service"
      identifiers = ["ecs-tasks.amazonaws.com"]
    }
  }
}
resource "aws_iam_role" "execution" {
  name               = "${local.name}-execution"
  assume_role_policy = data.aws_iam_policy_document.ecs_assume.json
}
resource "aws_iam_role_policy_attachment" "execution" {
  role       = aws_iam_role.execution.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy"
}
resource "aws_iam_role_policy" "secrets" {
  name = "read-event-secrets"
  role = aws_iam_role.execution.id
  policy = jsonencode({
    Version   = "2012-10-17"
    Statement = [{ Effect = "Allow", Action = ["secretsmanager:GetSecretValue"], Resource = [aws_db_instance.postgres.master_user_secret[0].secret_arn, aws_secretsmanager_secret.admin.arn] }]
  })
}
resource "aws_ecs_cluster" "event" { name = local.name }

locals {
  db_secret = aws_db_instance.postgres.master_user_secret[0].secret_arn
  log_config = {
    logDriver = "awslogs"
    options = {
      awslogs-group         = aws_cloudwatch_log_group.event.name
      awslogs-region        = data.aws_region.current.name
      awslogs-stream-prefix = "event"
    }
  }
}

resource "aws_ecs_task_definition" "migration" {
  family                   = "${local.name}-migration"
  network_mode             = "awsvpc"
  requires_compatibilities = ["FARGATE"]
  cpu                      = "256"
  memory                   = "512"
  execution_role_arn       = aws_iam_role.execution.arn
  container_definitions = jsonencode([{
    name             = "flyway", image = local.image.flyway, essential = true, command = ["migrate"]
    environment      = [{ name = "FLYWAY_URL", value = local.db_url }, { name = "FLYWAY_CONNECT_RETRIES", value = "20" }]
    secrets          = [{ name = "FLYWAY_USER", valueFrom = "${local.db_secret}:username::" }, { name = "FLYWAY_PASSWORD", valueFrom = "${local.db_secret}:password::" }]
    logConfiguration = local.log_config
  }])
}

# This task is run explicitly once, after Flyway and before the app starts.
# Its image contains only the selected quiz and prize configuration.
resource "aws_ecs_task_definition" "seed" {
  family                   = "${local.name}-seed"
  network_mode             = "awsvpc"
  requires_compatibilities = ["FARGATE"]
  cpu                      = "256"
  memory                   = "512"
  execution_role_arn       = aws_iam_role.execution.arn
  container_definitions = jsonencode([{
    name    = "seed", image = "${aws_ecr_repository.images["flyway"].repository_url}:seed", essential = true
    command = ["psql", "-v", "ON_ERROR_STOP=1", "-f", "/seed.sql"]
    environment = [
      { name = "PGHOST", value = aws_db_instance.postgres.address },
      { name = "PGDATABASE", value = "bigbang" },
      { name = "PGSSLMODE", value = "require" }
    ]
    secrets = [
      { name = "PGUSER", valueFrom = "${local.db_secret}:username::" },
      { name = "PGPASSWORD", valueFrom = "${local.db_secret}:password::" }
    ]
    logConfiguration = local.log_config
  }])
}

resource "aws_ecs_task_definition" "app" {
  family                   = "${local.name}-app"
  network_mode             = "awsvpc"
  requires_compatibilities = ["FARGATE"]
  cpu                      = "512"
  memory                   = "1024"
  execution_role_arn       = aws_iam_role.execution.arn
  container_definitions = jsonencode([
    {
      name         = "backend", image = local.image.backend, essential = true
      portMappings = [{ containerPort = 8080, protocol = "tcp" }]
      environment = [
        { name = "DB_URL", value = local.db_url },
        { name = "SESSION_COOKIE_SECURE", value = "true" },
        { name = "WS_ALLOWED_ORIGINS", value = "https://bigbang.edder.studio" }
      ]
      secrets = [
        { name = "DB_USERNAME", valueFrom = "${local.db_secret}:username::" },
        { name = "DB_PASSWORD", valueFrom = "${local.db_secret}:password::" },
        { name = "ADMIN_USERNAME", valueFrom = "${aws_secretsmanager_secret.admin.arn}:username::" },
        { name = "ADMIN_PASSWORD", valueFrom = "${aws_secretsmanager_secret.admin.arn}:password::" }
      ]
      logConfiguration = local.log_config
    },
    {
      name             = "frontend", image = local.image.frontend, essential = true
      portMappings     = [{ containerPort = 80, protocol = "tcp" }]
      logConfiguration = local.log_config
    }
  ])
}
resource "aws_ecs_service" "app" {
  name                               = local.name
  cluster                            = aws_ecs_cluster.event.id
  task_definition                    = aws_ecs_task_definition.app.arn
  desired_count                      = var.enable_service ? 1 : 0
  launch_type                        = "FARGATE"
  deployment_minimum_healthy_percent = 0
  deployment_maximum_percent         = 100
  health_check_grace_period_seconds  = 180
  network_configuration {
    subnets          = aws_subnet.public[*].id
    security_groups  = [aws_security_group.app.id]
    assign_public_ip = true
  }
  load_balancer {
    target_group_arn = aws_lb_target_group.app.arn
    container_name   = "frontend"
    container_port   = 80
  }
  depends_on = [aws_lb_listener.https, aws_iam_role_policy_attachment.execution, aws_iam_role_policy.secrets]
}
