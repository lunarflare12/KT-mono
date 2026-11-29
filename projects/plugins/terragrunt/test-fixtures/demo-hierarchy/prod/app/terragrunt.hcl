# Модуль приложения: читает common.hcl, зависит от сети, передаёт inputs в модуль app.
include "root" {
  path   = "${get_terragrunt_dir()}/../../terragrunt.hcl"
  expose = true
}

include "env" {
  path   = find_in_parent_folders("terragrunt.hcl")
  expose = true
}

locals {
  common        = read_terragrunt_config(find_in_parent_folders("common.hcl"))
  instance_type = "t3.medium"
}

dependency "network" {
  config_path = "../network"

  mock_outputs = {
    vpc_id     = "vpc-00000000"
    subnet_ids = ["subnet-00000000"]
  }
}

terraform {
  source = "../../modules/app"
}

inputs = {
  name          = "${include.env.locals.name}-app"
  vpc_id        = dependency.network.outputs.vpc_id
  subnet_ids    = dependency.network.outputs.subnet_ids
  instance_type = local.instance_type
  owner         = local.common.locals.owner
}
