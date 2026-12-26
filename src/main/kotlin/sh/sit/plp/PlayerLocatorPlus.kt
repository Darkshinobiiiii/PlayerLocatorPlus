package sh.sit.plp

import org.slf4j.LoggerFactory
import sh.sit.plp.config.ConfigManager

object PlayerLocatorPlus {
    const val MOD_ID = "player-locator-plus"
    val logger = LoggerFactory.getLogger("player-locator-plus")!!

    val config get() = ConfigManager.getConfig()
}
