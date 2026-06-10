variable "aws_region" {
  type    = string
  default = "us-east-1"
}

variable "ecr_image_uri" {
  type = string
}

variable "claude_api_key" {
  type      = string
  sensitive = true
}

variable "redis_host" {
  type = string
}

variable "firebase_service_account_base64" {
  type      = string
  sensitive = true
}

variable "vpc_id" {
  type = string
}

variable "subnet_ids" {
  type = list(string)
}
