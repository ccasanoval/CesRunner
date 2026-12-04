package com.cesoft.cesrunner.ui.aiagent.ai

import ai.koog.agents.core.agent.AIAgent
import ai.koog.agents.core.tools.ToolRegistry
import ai.koog.agents.core.tools.reflect.tools
import ai.koog.agents.features.eventHandler.feature.EventHandler
import ai.koog.prompt.executor.clients.deepseek.DeepSeekClientSettings
import ai.koog.prompt.executor.clients.deepseek.DeepSeekLLMClient
import ai.koog.prompt.executor.clients.deepseek.DeepSeekModels
import ai.koog.prompt.executor.clients.google.GoogleModels
import ai.koog.prompt.executor.clients.openai.OpenAIModels
import ai.koog.prompt.executor.clients.openrouter.OpenRouterModels
import ai.koog.prompt.executor.llms.MultiLLMPromptExecutor
import ai.koog.prompt.executor.llms.all.simpleGoogleAIExecutor
import ai.koog.prompt.executor.llms.all.simpleOllamaAIExecutor
import ai.koog.prompt.executor.llms.all.simpleOpenAIExecutor
import ai.koog.prompt.executor.llms.all.simpleOpenRouterExecutor
import ai.koog.prompt.executor.ollama.client.OllamaModels
import com.cesoft.cesrunner.domain.entity.ApiKeysDto
import com.cesoft.cesrunner.domain.usecase.GetLocationUC
import com.cesoft.cesrunner.domain.usecase.ai.FilterTracksUC
import com.cesoft.cesrunner.domain.usecase.ai.GetNearTracksUC

class RunsAgent {
    enum class Model { GEMINI, OPENAI, OPEN_ROUTER, OLLAMA, DEEPSEEK }

    companion object {
        /// Ollama runs locally and doesn't need a key
        fun apiKeyFor(model: Model, keys: ApiKeysDto): String = when(model) {
            Model.GEMINI -> keys.gemini
            Model.OPENAI -> keys.openAi
            Model.OPEN_ROUTER -> keys.openRouter
            Model.DEEPSEEK -> keys.deepSeek
            Model.OLLAMA -> ""
        }
        fun needsApiKey(model: Model) = model != Model.OLLAMA
    }

    private val _agent: AIAgent<String, String>

    private val systemPrompt: String =
        " You are a helpful assistant that answers questions about the user runs. " +
        " You can access the runs with some tools you can call." +
        " A tool called searchByLocationNear let you get the runs near the current location." +
        " One tool lets you list all the runs with their fields, so you can filter by the fields. " +
        " Each tool returns a json with the values requested." +
        " Each run has the fields: id (an identifier), name (the run name or title)," +
            " timeIni (start time as date), timeEnd (end time as date), distance (of the run, in meters)," +
            " time (duration in hours and minutes), vo2Max (a value related to fitness), and " +
            " location (and object containing the latitude and longitude of the run)." +
        " After your text response, show the runs as json selected as the answer." +
        " If the user ask for a run that is near here, you must first call the tool to get the" +
            " current location and then the tool to get the runs"

    constructor(
        model: Model,
        apiKey: String,
        filterTracks: FilterTracksUC,
        getLocation: GetLocationUC,
        getNearTracks: GetNearTracksUC,
        onAgentCompleted: (String) -> Unit,
        onAgentExecutionFailed: (Throwable) -> Unit,
    ) {
        val toolRegistry = ToolRegistry {
            tools(RunsToolSet(filterTracks, getLocation, getNearTracks))
        }
        val eventHandler = RunsEventHandler.getEventHandlerConfig(
            onAgentCompleted, onAgentExecutionFailed)

        val temperature = 0.2
        val strategy = strategyStr

        _agent = when (model) {
            Model.GEMINI -> {
                AIAgent<String, String>(
                    promptExecutor = simpleGoogleAIExecutor(apiKey),
                    systemPrompt = systemPrompt,
                    llmModel = GoogleModels.Gemini2_0FlashLite,
                    installFeatures = { install(EventHandler, eventHandler) },
                    toolRegistry = toolRegistry,
                    strategy = strategy,
                    temperature = temperature,
                )
            }
            //NOTE: DEEPSEEK = 402 Payment Required
            Model.DEEPSEEK -> {
                AIAgent(
                    promptExecutor = MultiLLMPromptExecutor(
                        DeepSeekLLMClient(
                            apiKey = apiKey,
                            settings = DeepSeekClientSettings()
                        )
                    ),
                    systemPrompt = systemPrompt,
                    llmModel = DeepSeekModels.DeepSeekReasoner,
                    installFeatures = { install(EventHandler, eventHandler) },
                    toolRegistry = toolRegistry,
                    strategy = strategy,
                    temperature = temperature,
                )
            }
            Model.OPENAI -> {
                AIAgent(
                    promptExecutor = simpleOpenAIExecutor(apiKey),
                    systemPrompt = systemPrompt,
                    llmModel = OpenAIModels.Chat.GPT5Nano,
                    installFeatures = { install(EventHandler, eventHandler) },
                    toolRegistry = toolRegistry,
                    strategy = strategy,
                    temperature = temperature,
                )
            }
            Model.OPEN_ROUTER -> {
                AIAgent(
                    promptExecutor = simpleOpenRouterExecutor(apiKey),
                    systemPrompt = systemPrompt,
                    llmModel = OpenRouterModels.Claude3Haiku, //.Gemini2_5FlashLite,
                    installFeatures = { install(EventHandler, eventHandler) },
                    toolRegistry = toolRegistry,
                    strategy = strategy,
                    temperature = temperature,
                )
            }
            Model.OLLAMA -> {//TODO: How does it work?
                AIAgent(
                    promptExecutor = simpleOllamaAIExecutor("http://"),
                    systemPrompt = systemPrompt,
                    llmModel = OllamaModels.Groq.LLAMA_3_GROK_TOOL_USE_8B,
                    installFeatures = { install(EventHandler, eventHandler) },
                    toolRegistry = toolRegistry,
                    strategy = strategy,
                    temperature = temperature,
                )
            }
        }
    }

    suspend fun run(prompt: String) { _agent.run(prompt) }

}