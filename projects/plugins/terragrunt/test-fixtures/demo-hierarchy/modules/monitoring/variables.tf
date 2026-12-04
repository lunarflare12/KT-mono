# Входные переменные модуля мониторинга.
variable "target_url" {
  type = string
}

variable "vpc_id" {
  type = string
}

variable "retention_days" {
  type    = number
  default = 7
}

variable "cost_center" {
  type = string
}
