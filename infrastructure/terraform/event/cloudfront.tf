data "aws_cloudfront_cache_policy" "disabled" { name = "Managed-CachingDisabled" }
data "aws_cloudfront_origin_request_policy" "viewer" { name = "Managed-AllViewerExceptHostHeader" }

resource "aws_cloudfront_distribution" "event" {
  count               = var.enable_cloudfront ? 1 : 0
  enabled             = true
  is_ipv6_enabled     = true
  aliases             = ["bigbang.edder.studio"]
  default_root_object = "index.html"
  price_class         = "PriceClass_100"
  origin {
    domain_name = "origin-bigbang.edder.studio"
    origin_id   = "event-alb"
    custom_origin_config {
      http_port              = 80
      https_port             = 443
      origin_protocol_policy = "https-only"
      origin_ssl_protocols   = ["TLSv1.2"]
    }
  }
  default_cache_behavior {
    target_origin_id         = "event-alb"
    viewer_protocol_policy   = "redirect-to-https"
    allowed_methods          = ["GET", "HEAD", "OPTIONS", "PUT", "PATCH", "POST", "DELETE"]
    cached_methods           = ["GET", "HEAD"]
    cache_policy_id          = data.aws_cloudfront_cache_policy.disabled.id
    origin_request_policy_id = data.aws_cloudfront_origin_request_policy.viewer.id
    compress                 = true
  }
  restrictions {
    geo_restriction { restriction_type = "none" }
  }
  viewer_certificate {
    acm_certificate_arn      = var.cloudfront_certificate_arn
    ssl_support_method       = "sni-only"
    minimum_protocol_version = "TLSv1.2_2021"
  }
}

output "origin_dns_target" { value = aws_lb.event.dns_name }
output "cloudfront_dns_target" { value = try(aws_cloudfront_distribution.event[0].domain_name, null) }
output "repositories" { value = { for k, v in aws_ecr_repository.images : k => v.repository_url } }
output "cluster" { value = aws_ecs_cluster.event.name }
output "migration_task_definition" { value = aws_ecs_task_definition.migration.arn }
output "seed_task_definition" { value = aws_ecs_task_definition.seed.arn }
output "public_subnets" { value = aws_subnet.public[*].id }
output "app_security_group" { value = aws_security_group.app.id }
output "admin_secret_arn" { value = aws_secretsmanager_secret.admin.arn }
