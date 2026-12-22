package io.github.m3rcury02.liftlog.plan

import io.github.m3rcury02.liftlog.readRepoFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CompactJsonTest {
    @Test
    fun onlySpacesBetweenValuesGo() {
        val json = "{\n  \"a\" : [ 1, 2 ],\n  \"b\": \"two  spaces, a \\\"quote\\\" { and a \\\\\",\n  \"c\": [ { \"d\": null } ]\n}"
        assertEquals("{\"a\":[1,2],\"b\":\"two  spaces, a \\\"quote\\\" { and a \\\\\",\"c\":[\n{\"d\":null}]}", CompactJson.of(json))
    }

    @Test
    fun brokenJsonStaysAsItIs() {
        listOf("{ \"a\": \"unclosed }", "{ \"a\": 1, }", "").forEach { assertEquals(it, CompactJson.of(it)) }
    }

    @Test
    fun theRealPlanIsTheSamePlanInHalfTheSpace() {
        val plan = PlanValidator.validateJson(readRepoFile("examples/current-plan.liftplan.json")).plan!!
        val compact = PlanValidator.encodeCompact(plan)
        assertEquals(plan, PlanValidator.validateJson(compact).plan)
        assertTrue(compact.length * 10 < PlanValidator.encode(plan).length * 6)
    }
}
