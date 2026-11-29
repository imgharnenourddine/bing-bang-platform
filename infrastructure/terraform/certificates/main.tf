terraform {
  required_version = ">= 1.10"
  backend "s3" {
    bucket       = "bigbang-event-tfstate-089496390808-eu-west-3"
    key          = "certificates/terraform.tfstate"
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
  region = "eu-west-3"
}

provider "aws" {
  alias  = "cloudfront"
  region = "us-east-1"
}

data "aws_caller_identity" "current" {}

resource "aws_acm_certificate" "origin" {
  domain_name       = "origin-bigbang.edder.studio"
  validation_method = "DNS"

  lifecycle {
    create_before_destroy = true
    precondition {
      condition     = data.aws_caller_identity.current.account_id == "089496390808"
      error_message = "Refusing to create certificates outside the intended AWS account."
    }
  }
  tags = { Project = "bigbang", Purpose = "origin" }
}

resource "aws_acm_certificate" "cloudfront" {
  provider          = aws.cloudfront
  domain_name       = "bigbang.edder.studio"
  validation_method = "DNS"

  lifecycle {
    create_before_destroy = true
    precondition {
      condition     = data.aws_caller_identity.current.account_id == "089496390808"
      error_message = "Refusing to create certificates outside the intended AWS account."
    }
  }
  tags = { Project = "bigbang", Purpose = "cloudfront" }
}

# The event can use the ALB directly while CloudFront account verification is
# pending. The origin SAN keeps the same certificate usable with CloudFront.
resource "aws_acm_certificate" "direct" {
  domain_name               = "bigbang.edder.studio"
  subject_alternative_names = ["origin-bigbang.edder.studio"]
  validation_method         = "DNS"
  lifecycle {
    create_before_destroy = true
    precondition {
      condition     = data.aws_caller_identity.current.account_id == "089496390808"
      error_message = "Refusing to create certificates outside the intended AWS account."
    }
  }
  tags = { Project = "bigbang", Purpose = "direct-https" }
}

output "certificate_arns" {
  value = {
    cloudfront = aws_acm_certificate.cloudfront.arn
    origin     = aws_acm_certificate.origin.arn
    direct     = aws_acm_certificate.direct.arn
  }
}

output "hostinger_validation_records" {
  description = "Add both ACM validation CNAME records to the authoritative DNS provider."
  value = {
    cloudfront = tolist(aws_acm_certificate.cloudfront.domain_validation_options)
    origin     = tolist(aws_acm_certificate.origin.domain_validation_options)
    direct     = tolist(aws_acm_certificate.direct.domain_validation_options)
  }
}
