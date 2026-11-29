terraform {
  required_version = ">= 1.10"
  backend "s3" {
    bucket       = "bigbang-event-tfstate-089496390808-eu-west-3"
    key          = "event/terraform.tfstate"
    region       = "eu-west-3"
    encrypt      = true
    use_lockfile = true
  }
  required_providers {
    aws = {
      source  = "hashicorp/aws"
      version = "~> 5.0"
    }
  }
}

provider "aws" {
  region              = "eu-west-3"
  allowed_account_ids = ["089496390808"]
  default_tags { tags = { Project = "bigbang" } }
}

data "aws_availability_zones" "available" { state = "available" }
data "aws_caller_identity" "current" {}
data "aws_region" "current" {}

variable "enable_service" {
  description = "Set only after images have been pushed and the migration task succeeds."
  type        = bool
  default     = false
}
variable "enable_cloudfront" {
  description = "Set after both ACM certificates have been issued."
  type        = bool
  default     = false
}
variable "image_tag" {
  type    = string
  default = "event"
}
variable "backend_image_tag" {
  description = "Optional backend-only release tag; other images keep image_tag."
  type        = string
  default     = null
}
variable "origin_certificate_arn" { type = string }
variable "cloudfront_certificate_arn" { type = string }

locals {
  name   = "bigbang-event"
  db_url = "jdbc:postgresql://${aws_db_instance.postgres.address}:5432/bigbang?sslmode=require"
  image  = { for k, v in aws_ecr_repository.images : k => "${v.repository_url}:${k == "backend" && var.backend_image_tag != null ? var.backend_image_tag : var.image_tag}" }
}
