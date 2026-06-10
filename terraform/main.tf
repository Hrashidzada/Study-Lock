terraform {
  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.0"
    }
  }
}

provider "aws" {
  region = var.aws_region
}

# --- ECS Cluster ---

resource "aws_ecs_cluster" "studylock" {
  name = "studylock-cluster"
}

# --- ECS Task Definition ---

resource "aws_ecs_task_definition" "studylock" {
  family                   = "studylock-backend"
  requires_compatibilities = ["FARGATE"]
  network_mode             = "awsvpc"
  cpu                      = "256"
  memory                   = "512"
  execution_role_arn       = aws_iam_role.ecs_execution.arn

  container_definitions = jsonencode([
    {
      name  = "studylock-backend"
      image = "${var.ecr_image_uri}:latest"
      portMappings = [
        { containerPort = 8080, protocol = "tcp" }
      ]
      secrets = [
        { name = "CLAUDE_API_KEY",                  valueFrom = aws_ssm_parameter.claude_api_key.arn },
        { name = "REDIS_HOST",                       valueFrom = aws_ssm_parameter.redis_host.arn },
        { name = "FIREBASE_SERVICE_ACCOUNT_BASE64",  valueFrom = aws_ssm_parameter.firebase_sa.arn }
      ]
      logConfiguration = {
        logDriver = "awslogs"
        options = {
          awslogs-group         = "/ecs/studylock"
          awslogs-region        = var.aws_region
          awslogs-stream-prefix = "ecs"
        }
      }
    }
  ])
}

# --- ECS Service ---

resource "aws_ecs_service" "studylock" {
  name            = "studylock-backend"
  cluster         = aws_ecs_cluster.studylock.id
  task_definition = aws_ecs_task_definition.studylock.arn
  desired_count   = 2
  launch_type     = "FARGATE"

  network_configuration {
    subnets         = var.subnet_ids
    security_groups = [aws_security_group.studylock.id]
  }
}

# --- Security Group ---

resource "aws_security_group" "studylock" {
  name   = "studylock-sg"
  vpc_id = var.vpc_id

  ingress {
    from_port   = 8080
    to_port     = 8080
    protocol    = "tcp"
    cidr_blocks = ["0.0.0.0/0"]
  }

  egress {
    from_port   = 0
    to_port     = 0
    protocol    = "-1"
    cidr_blocks = ["0.0.0.0/0"]
  }
}

# --- IAM ---

resource "aws_iam_role" "ecs_execution" {
  name = "studylock-ecs-execution"

  assume_role_policy = jsonencode({
    Version = "2012-10-17"
    Statement = [{
      Action    = "sts:AssumeRole"
      Effect    = "Allow"
      Principal = { Service = "ecs-tasks.amazonaws.com" }
    }]
  })
}

resource "aws_iam_role_policy_attachment" "ecs_execution" {
  role       = aws_iam_role.ecs_execution.name
  policy_arn = "arn:aws:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy"
}

# --- SSM Parameters (secrets) ---

resource "aws_ssm_parameter" "claude_api_key" {
  name  = "/studylock/claude-api-key"
  type  = "SecureString"
  value = var.claude_api_key
}

resource "aws_ssm_parameter" "redis_host" {
  name  = "/studylock/redis-host"
  type  = "String"
  value = var.redis_host
}

resource "aws_ssm_parameter" "firebase_sa" {
  name  = "/studylock/firebase-service-account"
  type  = "SecureString"
  value = var.firebase_service_account_base64
}

# --- CloudWatch Logs ---

resource "aws_cloudwatch_log_group" "studylock" {
  name              = "/ecs/studylock"
  retention_in_days = 7
}
