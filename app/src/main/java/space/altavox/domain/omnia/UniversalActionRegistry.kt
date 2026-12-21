package space.altavox.domain.omnia

import javax.inject.Inject
import javax.inject.Singleton
import space.altavox.domain.model.PosPermission

/**
 * Thread-safe centralized registry for strongly typed contextual actions across Universal POS.
 *
 * Enforces unique, well-formed [UniversalActionId] keys, tracks owning modules, and exposes
 * query helpers by entity type, category, module, and [PosPermission], as well as full
 * precondition + RBAC resolution via [OmniaActionPolicyEvaluator].
 */
@Singleton
class UniversalActionRegistry private constructor(loadDefaults: Boolean) {

    @Inject
    constructor() : this(loadDefaults = true)

    private val lock = Any()
    private val definitionsById = LinkedHashMap<String, OmniaActionDefinition>()
    private val registeredModules = LinkedHashSet<String>()

    init {
        if (loadDefaults) {
            OmniaModuleRegistrars.registerDefaults(this)
        }
    }

    fun registerModule(moduleId: String, block: UniversalActionRegistry.() -> Unit) {
        val cleanModule = moduleId.trim()
        require(cleanModule.isNotBlank()) { "Action moduleId must not be blank" }
        synchronized(lock) {
            if (!registeredModules.add(cleanModule)) return
            block()
        }
    }

    fun register(definition: OmniaActionDefinition, allowOverwrite: Boolean = false) {
        require(definition.actionId.isNotBlank()) { "Omnia actionId must not be blank" }
        require(UniversalActionId.VALID_PATTERN.matches(definition.actionId)) {
            "Action ID '${definition.actionId}' must be dot-separated lowercase (e.g. 'product.edit')"
        }
        require(definition.moduleId.isNotBlank()) {
            "Action '${definition.actionId}' must declare a non-blank moduleId"
        }
        require(definition.entityTypes.isNotEmpty()) {
            "Action '${definition.actionId}' must target at least one entity type"
        }
        require(definition.labelEn.isNotBlank()) {
            "Action '${definition.actionId}' must declare a non-blank English label"
        }
        synchronized(lock) {
            if (!allowOverwrite && definitionsById.containsKey(definition.actionId)) {
                throw IllegalArgumentException(
                    "Duplicate Universal action ID '${definition.actionId}' is already registered"
                )
            }
            definitionsById[definition.actionId] = definition
            if (definition.moduleId.isNotBlank()) {
                registeredModules.add(definition.moduleId.trim())
            }
        }
    }

    fun registerOrReplace(definition: OmniaActionDefinition) {
        register(definition, allowOverwrite = true)
    }

    fun registerAll(definitions: Iterable<OmniaActionDefinition>, allowOverwrite: Boolean = false) {
        synchronized(lock) {
            definitions.forEach { register(it, allowOverwrite = allowOverwrite) }
        }
    }

    fun findById(actionId: String): OmniaActionDefinition? = synchronized(lock) {
        definitionsById[actionId]
    }

    fun findById(actionId: UniversalActionId): OmniaActionDefinition? = findById(actionId.value)

    fun contains(actionId: String): Boolean = synchronized(lock) {
        definitionsById.containsKey(actionId)
    }

    fun contains(actionId: UniversalActionId): Boolean = contains(actionId.value)

    fun allActions(): List<OmniaActionDefinition> = synchronized(lock) {
        definitionsById.values.toList()
    }

    fun actionsFor(entityType: OmniaEntityType): List<OmniaActionDefinition> = synchronized(lock) {
        definitionsById.values.filter { entityType in it.entityTypes }
    }

    fun actionsByCategory(category: OmniaActionCategory): List<OmniaActionDefinition> = synchronized(lock) {
        definitionsById.values.filter { it.category == category }
    }

    fun actionsByModule(moduleId: String): List<OmniaActionDefinition> = synchronized(lock) {
        definitionsById.values.filter { it.moduleId == moduleId }
    }

    fun actionsRequiringPermission(permission: PosPermission): List<OmniaActionDefinition> = synchronized(lock) {
        definitionsById.values.filter {
            permission in it.requiredPermissions || permission in it.anyOfPermissions
        }
    }

    fun resolveFor(
        record: OmniaRecordRef,
        context: OmniaActionContext,
        recommendations: List<OmniaRecommendation> = emptyList()
    ): List<OmniaResolvedAction> = OmniaActionPolicyEvaluator.resolveAll(
        definitions = actionsFor(record.entityType),
        record = record,
        context = context,
        recommendations = recommendations
    )

    fun search(
        query: String,
        entityType: OmniaEntityType? = null,
        isSwahili: Boolean = false
    ): List<OmniaActionDefinition> {
        val needle = query.trim().lowercase()
        val pool = if (entityType != null) actionsFor(entityType) else allActions()
        if (needle.isEmpty()) return pool
        return pool.filter { def ->
            def.label(isSwahili).lowercase().contains(needle) ||
                def.labelEn.lowercase().contains(needle) ||
                def.labelSw.lowercase().contains(needle) ||
                def.descriptionEn.lowercase().contains(needle) ||
                def.descriptionSw.lowercase().contains(needle) ||
                def.actionId.lowercase().contains(needle) ||
                def.category.labelEn.lowercase().contains(needle) ||
                def.keywords.any { it.lowercase().contains(needle) }
        }
    }

    fun moduleIds(): Set<String> = synchronized(lock) { registeredModules.toSet() }

    fun count(): Int = synchronized(lock) { definitionsById.size }

    fun validateIntegrity(): List<String> = synchronized(lock) {
        val issues = mutableListOf<String>()
        definitionsById.forEach { (key, def) ->
            if (key != def.actionId) issues.add("Key mismatch: $key vs ${def.actionId}")
            if (!UniversalActionId.VALID_PATTERN.matches(def.actionId)) {
                issues.add("Malformed actionId: ${def.actionId}")
            }
            if (def.moduleId.isBlank()) issues.add("Blank moduleId on ${def.actionId}")
            if (def.entityTypes.isEmpty()) issues.add("Empty entityTypes on ${def.actionId}")
            if (def.labelEn.isBlank()) issues.add("Blank labelEn on ${def.actionId}")
            if (def.labelSw.isBlank()) issues.add("Blank labelSw on ${def.actionId}")
        }
        issues
    }

    companion object {
        fun createEmpty(): UniversalActionRegistry = UniversalActionRegistry(loadDefaults = false)
    }
}
