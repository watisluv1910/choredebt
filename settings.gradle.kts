rootProject.name = "choredebt"

include("bootstrap")
include("domain")
include("usecase")
include("adapters:inbound-rest")
include("adapters:outbound-db")
include("adapters:inbound-tg")
