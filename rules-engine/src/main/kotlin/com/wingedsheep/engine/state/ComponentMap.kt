package com.wingedsheep.engine.state

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * The immutable map behind [ComponentContainer]: an array of components in insertion order, whose
 * keys are described by a [ComponentShape] shared with every other map of the same types in the same
 * order.
 *
 * An entity has a handful of components and most questions about it are "does it have this rare
 * one?", so [find] first asks the shape's 64-bit summary of the keys, and usually answers "no"
 * without looking at them. Replacing a component copies one array and shares the keys.
 */
@PublishedApi
internal class ComponentMap private constructor(
    private val shape: ComponentShape,
    private val components: Array<Component>,
) : AbstractMap<Class<*>, Component>() {

    override val size: Int get() = components.size

    fun find(type: Class<*>): Component? {
        val at = shape.positionOf(type)
        return if (at < 0) null else components[at]
    }

    override fun get(key: Class<*>): Component? = find(key)

    override fun containsKey(key: Class<*>): Boolean = shape.positionOf(key) >= 0

    /** This map with [type] mapped to [component]: in place when present, else added at the end. */
    fun with(type: Class<*>, component: Component): ComponentMap {
        val at = shape.positionOf(type)
        if (at >= 0) {
            val replaced = components.clone()
            replaced[at] = component
            return ComponentMap(shape, replaced)
        }
        return ComponentMap(shape.adding(type), components + component)
    }

    /** This map without [type]; the other components keep their order. */
    fun without(type: Class<*>): ComponentMap {
        val at = shape.positionOf(type)
        if (at < 0) return this
        if (size == 1) return EMPTY
        return ComponentMap(shape.removing(type), Array(size - 1) { components[if (it < at) it else it + 1] })
    }

    /** Whether this and [other] hold the very same components, disregarding those of the [ignored] types. */
    fun sameExcept(other: ComponentMap, ignored: Set<Class<*>>): Boolean =
        holdsAllOf(other, ignored) && (shape === other.shape || other.holdsAllOf(this, ignored))

    /** Whether this is known to have the same keys as [other]: true after replacing a component, never wrongly true. */
    fun sameTypes(other: ComponentMap): Boolean = shape === other.shape

    private fun holdsAllOf(other: ComponentMap, ignored: Set<Class<*>>): Boolean {
        val types = shape.types
        val otherTypes = other.shape.types
        for (at in otherTypes.indices) {
            val type = otherTypes[at]
            val here = if (at < types.size && types[at] === type) components[at] else find(type)
            if (here !== other.components[at] && type !in ignored) return false
        }
        return true
    }

    override val values: Collection<Component> get() = components.asList()

    override val entries: Set<Map.Entry<Class<*>, Component>> get() = Entries()

    private inner class Entries : AbstractSet<Map.Entry<Class<*>, Component>>() {
        override val size: Int get() = components.size
        override fun iterator() = object : Iterator<Map.Entry<Class<*>, Component>> {
            private var next = 0
            override fun hasNext(): Boolean = next < components.size
            override fun next(): Map.Entry<Class<*>, Component> {
                if (next >= components.size) throw NoSuchElementException()
                val at = next++
                return java.util.AbstractMap.SimpleImmutableEntry(shape.types[at], components[at])
            }
        }
    }

    companion object {
        val EMPTY = ComponentMap(ComponentShape.EMPTY, emptyArray())

        /** [map] as a [ComponentMap], itself when it already is one. */
        fun of(map: Map<Class<*>, Component>): ComponentMap {
            if (map is ComponentMap) return map
            if (map.isEmpty()) return EMPTY
            return ComponentMap(
                map.keys.fold(ComponentShape.EMPTY) { shape, type -> shape.adding(type) },
                map.values.toTypedArray(),
            )
        }
    }
}

/**
 * The keys of a [ComponentMap], in insertion order. A game's entities come in few combinations, so
 * they share their shapes: reading one entity after another finds the keys already in the CPU cache,
 * where an array per entity had to be fetched each time.
 *
 * Shapes are reached from [EMPTY] by [adding] and [removing] types, and remember where that led.
 */
internal class ComponentShape private constructor(val types: Array<Class<*>>) {
    /** The [bit] of every key; a clear bit proves a type absent, a set one may be a collision. */
    private val present: Long = types.fold(0L) { bits, type -> bits or bit(type) }

    /** [types] by hash, in an open-addressed table of a power-of-two length that is at most a quarter full. */
    private val table: Array<Class<*>?> = arrayOfNulls(Integer.highestOneBit(maxOf(types.size, 1)) * 8)
    private val positions = IntArray(table.size)

    private val added = ConcurrentHashMap<Class<*>, ComponentShape>(4)
    private val removed = ConcurrentHashMap<Class<*>, ComponentShape>(4)

    init {
        for (at in types.indices) {
            var slot = types[at].hashCode() and (table.size - 1)
            while (table[slot] != null) slot = (slot + 1) and (table.size - 1)
            table[slot] = types[at]
            positions[slot] = at
        }
    }

    /** Where [type] is in [types], or -1. */
    fun positionOf(type: Class<*>): Int {
        val hash = type.hashCode()
        if (present and (1L shl hash) == 0L) return -1
        val table = table
        val mask = table.size - 1
        var slot = hash and mask
        while (true) {
            val here = table[slot] ?: return -1
            if (here === type) return positions[slot]
            slot = (slot + 1) and mask
        }
    }

    /** This shape with [type], which it doesn't have yet, at the end. */
    fun adding(type: Class<*>): ComponentShape = added[type] ?: remember(added, type, ComponentShape(types + type))

    /** This shape without [type], which it has. */
    fun removing(type: Class<*>): ComponentShape =
        removed[type] ?: remember(removed, type, ComponentShape(types.filterNot { it === type }.toTypedArray()))

    private fun remember(steps: ConcurrentHashMap<Class<*>, ComponentShape>, type: Class<*>, next: ComponentShape): ComponentShape {
        // A shape nobody remembers still works, so a process that somehow meets endless combinations
        // stops sharing instead of leaking.
        if (remembered.get() >= MAX_REMEMBERED) return next
        return steps.putIfAbsent(type, next) ?: next.also { remembered.incrementAndGet() }
    }

    companion object {
        private const val MAX_REMEMBERED = 20_000
        private val remembered = AtomicInteger()

        val EMPTY = ComponentShape(emptyArray())

        private fun bit(type: Class<*>): Long = 1L shl type.hashCode()
    }
}
