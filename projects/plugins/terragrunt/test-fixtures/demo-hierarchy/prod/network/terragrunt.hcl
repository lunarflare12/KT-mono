# Модуль сети: включает корень и окружение, пробрасывает inputs в Terraform-модуль.
include "root" {
  path   = "${get_terragrunt_dir()}/../../terragrunt.hcl"
  expose = true
}

include "env" {
  path   = find_in_parent_folders("terragrunt.hcl")
  expose = true
}

terraform {
  source = "../../modules/network"
}

inputs = {
  name       = include.env.locals.name
  cidr_block = include.env.locals.cidr_block
  region     = include.root.locals.region
}
