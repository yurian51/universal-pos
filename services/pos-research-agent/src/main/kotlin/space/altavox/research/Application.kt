package space.altavox.research

import io.ktor.client.HttpClient
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation as ClientNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.call
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

private val codec = Json { ignoreUnknownKeys = true; isLenient = true }
private val github = HttpClient(CIO) {
    install(ClientNegotiation) { json(codec) }
}

@Serializable
data class ResearchRequest(val query: String, val maxResults: Int = 8)

@Serializable
data class ResearchFinding(
    val title: String, val url: String, val repository: String,
    val updatedAt: String, val summary: String, val labels: List<String>
)

fun main() {
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8787
    embeddedServer(Netty, port = port, host = "0.0.0.0") {
        install(ContentNegotiation) { json(codec) }
        routing {
            get("/health") { call.respond(mapOf("status" to "ok", "service" to "pos-research-agent")) }
            post("/research/github") {
                val req = runCatching { call.receive<ResearchRequest>() }.getOrNull()
                if (req == null || req.query.isBlank() || req.query.length > 180) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "query is required (1..180 chars)"))
                    return@post
                }
                val result = runCatching { searchGithub(req.query.trim(), req.maxResults.coerceIn(1, 10)) }
                    .getOrElse {
                        call.respond(HttpStatusCode.BadGateway, mapOf("error" to "GitHub search failed", "detail" to (it.message ?: "unknown")))
                        return@post
                    }
                call.respond(result)
            }
        }
    }.start(wait = true)
}

private suspend fun searchGithub(query: String, limit: Int): List<ResearchFinding> {
    val token = System.getenv("GITHUB_TOKEN")
    val response = github.get("https://api.github.com/search/issues") {
        parameter("q", "$query is:open")
        parameter("per_page", limit)
        header("Accept", "application/vnd.github+json")
        header("X-GitHub-Api-Version", "2022-11-28")
        if (!token.isNullOrBlank()) header("Authorization", "Bearer $token")
    }
    if (response.status.value !in 200..299) error("GitHub API HTTP " + response.status.value)
    val root = codec.parseToJsonElement(response.bodyAsText()).jsonObject
    return root["items"]?.jsonArray?.mapNotNull { item ->
        val obj = item.jsonObject
        val title = obj["title"]?.jsonPrimitive?.content ?: return@mapNotNull null
        val url = obj["html_url"]?.jsonPrimitive?.content ?: return@mapNotNull null
        val repo = obj["repository_url"]?.jsonPrimitive?.content?.substringAfterLast('/') ?: "unknown"
        val body = obj["body"]?.jsonPrimitive?.content.orEmpty()
        val labels = obj["labels"]?.jsonArray?.mapNotNull { it.jsonObject["name"]?.jsonPrimitive?.content }.orEmpty()
        ResearchFinding(title, url, repo, obj["updated_at"]?.jsonPrimitive?.content.orEmpty(),
            body.replace(Regex("\\s+"), " ").take(500), labels)
    }.orEmpty()
}
