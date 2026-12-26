package sh.sit.plp.config

import me.shedaniel.autoconfig.AutoConfig
import me.shedaniel.autoconfig.ConfigHolder

object ConfigManager {
    private lateinit var configHolder: ConfigHolder<ModConfig>

    fun init() {
        AutoConfig.register(ModConfig::class.java, ::KTomlConfigSerializer)
        configHolder = AutoConfig.getConfigHolder(ModConfig::class.java)
    }

    fun getConfig(): ModConfig = configHolder.config
}
