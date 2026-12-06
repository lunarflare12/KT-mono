# Выходы модуля сети, завязаны на var.name (демо, без реального ресурса).
output "vpc_id" {
  value = "vpc-${var.name}"
}

output "subnet_ids" {
  value = ["subnet-${var.name}"]
}
