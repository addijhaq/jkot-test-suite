package com.jkot.agent

import com.jkot.agent.config.AgentConfigParser
import com.jkot.common.config.AgentMode
import net.bytebuddy.agent.builder.AgentBuilder
import net.bytebuddy.description.type.TypeDescription
import net.bytebuddy.dynamic.DynamicType
import net.bytebuddy.utility.JavaModule
import org.slf4j.LoggerFactory
import java.lang.instrument.Instrumentation
import java.security.ProtectionDomain

/**
 * JKOT Java Agent entry point.
 *
 * Attach to any JVM application with:
 *   -javaagent:jkot-agent.jar -Djkot.mode=record -Djkot.storage.dir=./sessions
 */
object JkotAgent {

    private val logger = LoggerFactory.getLogger(JkotAgent::class.java)

    @JvmStatic
    fun premain(args: String?, instrumentation: Instrumentation) {
        initialize(args, instrumentation)
    }

    @JvmStatic
    fun agentmain(args: String?, instrumentation: Instrumentation) {
        initialize(args, instrumentation)
    }

    private fun initialize(args: String?, instrumentation: Instrumentation) {
        val config = AgentConfigParser.parse(args)

        logger.info("JKOT Agent starting in {} mode (version {})", config.mode, config.appVersion)

        if (config.mode == AgentMode.DISABLED) {
            logger.info("JKOT Agent is disabled, skipping instrumentation")
            return
        }

        val agentBuilder = AgentBuilder.Default()
            .with(AgentBuilder.RedefinitionStrategy.RETRANSFORMATION)
            .with(JkotListener())

        val builder = when (config.mode) {
            AgentMode.RECORD -> installRecordingInterceptors(agentBuilder, config)
            AgentMode.REPLAY -> installReplayInterceptors(agentBuilder, config)
            AgentMode.DISABLED -> agentBuilder
        }

        builder.installOn(instrumentation)
        logger.info("JKOT Agent instrumentation installed successfully")
    }

    private fun installRecordingInterceptors(
        builder: AgentBuilder,
        config: com.jkot.common.config.JkotConfig,
    ): AgentBuilder {
        // Phase 1: Servlet/Spring MVC interceptor
        // Phase 2: JDBC, Redis, HTTP client, Kafka interceptors
        // Each interceptor is registered here via builder.type(...).transform(...)
        logger.info("Installing recording interceptors (sample rate: {})", config.sampleRate)
        return builder
    }

    private fun installReplayInterceptors(
        builder: AgentBuilder,
        config: com.jkot.common.config.JkotConfig,
    ): AgentBuilder {
        // Replay mode: intercept dependency calls and return recorded responses
        logger.info("Installing replay interceptors")
        return builder
    }

    private class JkotListener : AgentBuilder.Listener {
        private val logger = LoggerFactory.getLogger(JkotListener::class.java)

        override fun onDiscovery(
            typeName: String,
            classLoader: ClassLoader?,
            module: JavaModule?,
            loaded: Boolean,
        ) = Unit

        override fun onTransformation(
            typeDescription: TypeDescription,
            classLoader: ClassLoader?,
            module: JavaModule?,
            loaded: Boolean,
            dynamicType: DynamicType,
        ) {
            logger.debug("Transformed: {}", typeDescription.name)
        }

        override fun onIgnored(
            typeDescription: TypeDescription,
            classLoader: ClassLoader?,
            module: JavaModule?,
            loaded: Boolean,
        ) = Unit

        override fun onError(
            typeName: String,
            classLoader: ClassLoader?,
            module: JavaModule?,
            loaded: Boolean,
            throwable: Throwable,
        ) {
            logger.error("Error transforming {}: {}", typeName, throwable.message)
        }

        override fun onComplete(
            typeName: String,
            classLoader: ClassLoader?,
            module: JavaModule?,
            loaded: Boolean,
        ) = Unit
    }
}
