rootProject.name = "choredebt"

include("bootstrap")
include("domain")
include("usecase")
include("test-support")
include("adapters:inbound-rest")
include("adapters:inbound-web")
include("adapters:outbound-db")
include("adapters:inbound-tg")
