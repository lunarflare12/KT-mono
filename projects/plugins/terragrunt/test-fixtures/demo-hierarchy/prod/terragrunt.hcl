# Промежуточный уровень окружения prod: подключает корень и задаёт свои locals.
include "root" {
  path   = find_in_parent_folders("terragrunt.hcl")
  expose = true
}

locals {
  env        = "prod"
  cidr_block = "10.10.0.0/16"
  name       = "${include.root.locals.project}-${local.env}"
}
