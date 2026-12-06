# Корневая конфигурация: общие locals и inputs для всей иерархии.
locals {
  org     = "veyrkor"
  region  = "eu-central-1"
  project = "demo"
}

inputs = {
  region = local.region
  tags = {
    org     = local.org
    project = local.project
  }
}
