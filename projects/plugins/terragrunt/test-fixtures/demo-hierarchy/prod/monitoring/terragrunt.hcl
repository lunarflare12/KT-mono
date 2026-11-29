# Модуль мониторинга: зависит от app и network, читает common.hcl.
include "root" {
  path   = "${get_terragrunt_dir()}/../../terragrunt.hcl"
  expose = true
}

include "env" {
  path   = find_in_parent_folders()
  expose = true
}

locals {
  common         = read_terragrunt_config(find_in_parent_folders("common.hcl"))
  retention_days = 30
}

dependency "app" {
  config_path = "../app"

  mock_outputs = {
    app_url = "https://app.example.invalid"
  }
}

dependency "network" {
  config_path = "../network"

  mock_outputs = {
    vpc_id = "vpc-00000000"
  }
}

terraform {
  source = "../../modules/monitoring"
}

inputs = {
  target_url     = dependency.app.outputs.app_url
  vpc_id         = dependency.network.outputs.vpc_id
  retention_days = local.retention_days
  cost_center    = local.common.locals.cost_center
}
