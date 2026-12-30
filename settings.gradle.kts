rootProject.name = "choredebt"

include("web")
include("worker")
include("domain")
include("usecase")
include("test-support")
include("adapters:inbound-rest")
include("adapters:inbound-web")
include("adapters:outbound-db")
include("adapters:outbound-keycloak")
include("adapters:outbound-push")
include("adapters:inbound-tg")
