# Ресурсы самописного провайдера mycorp: провайдер нигде не объявлен, навигация работает без его схемы.
resource "my_resource_1" "main" {
  name          = var.name
  instance_type = var.instance_type
  tags          = merge(var.tags, { owner = var.owner })

  network_interface {
    subnet_id = var.subnet_ids[0]
    vpc_id    = var.vpc_id
  }
}

resource "mycorp_service" "replica" {
  count     = 2
  parent_id = my_resource_1.main.id
  name      = "${var.name}-replica-${count.index}"
}

data "mycorp_image" "base" {
  family = "ubuntu"
  region = var.region
}
