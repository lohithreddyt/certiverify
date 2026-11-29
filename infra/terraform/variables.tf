variable "aws_region" {
  description = "AWS region to deploy into."
  type        = string
  default     = "ap-south-1"
}

variable "instance_type" {
  description = "EC2 size. Six Spring Boot services + PostgreSQL need >= 8 GiB RAM."
  type        = string
  default     = "t3.large"
}

variable "repo_url" {
  description = "HTTPS URL of the GitHub repository that contains this project (cloned onto the server)."
  type        = string
}

variable "repo_branch" {
  description = "Branch to deploy."
  type        = string
  default     = "main"
}

variable "key_name" {
  description = "Optional EC2 key pair name for SSH access. Leave empty to disable SSH."
  type        = string
  default     = ""
}

variable "ssh_allowed_cidr" {
  description = "CIDR allowed to SSH (only used when key_name is set), e.g. 203.0.113.4/32."
  type        = string
  default     = "0.0.0.0/32"
}

variable "api_allowed_cidr" {
  description = "CIDR allowed to reach the API gateway (port 8080). Public verification => open by default."
  type        = string
  default     = "0.0.0.0/0"
}

variable "admin_email" {
  description = "Email of the first ADMIN account (optional)."
  type        = string
  default     = ""
}

variable "admin_password" {
  description = "Password of the first ADMIN account (optional)."
  type        = string
  default     = ""
  sensitive   = true
}

variable "volume_size_gb" {
  description = "Root disk size."
  type        = number
  default     = 30
}
