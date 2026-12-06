# URL приложения — демо-значение на основе var.name.
output "app_url" {
  value = "https://${var.name}.example.invalid"
}

# Поле, объявленное в ресурсе: переход ведёт к аргументу name.
output "example_outputs" {
  value = my_resource_1.main.name
}

# Поле, которое возвращает провайдер: без схемы переход ведёт к блоку ресурса.
output "instance_id" {
  value = my_resource_1.main.id
}

# Аргумент вложенного блока через индекс.
output "subnet_id" {
  value = my_resource_1.main.network_interface[0].subnet_id
}

# Splat по ресурсу с count.
output "replica_names" {
  value = mycorp_service.replica[*].name
}

# Обращение внутри интерполяции строки.
output "first_replica" {
  value = "replica: ${mycorp_service.replica[0].id}"
}

# Источник данных самописного провайдера.
output "image_id" {
  value = data.mycorp_image.base.id
}
