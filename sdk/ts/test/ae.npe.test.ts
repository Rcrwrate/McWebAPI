/// <reference types="node" />
import assert from "node:assert";
import { describe, it } from "node:test";

import { WebApiClient } from "../src/client";
import * as v from "../src/validators";
import Joi from "joi";

const api = new WebApiClient({ baseUrl: "http://localhost:40002" })

const x = 110
const y = 94
const z = 205
const dimension = 0

const main = async () => {
    const r = await api.aeCPUs({ x, y, z, dimension })
    assert.ok(Joi.array().items(v.AECPUSchema).validate(r).error == undefined)
    return main()
}

const item = async () => {
    const r = await api.aeItems({ x, y, z, dimension })
    assert.ok(v.AEItemsResultSchema.validate(r).error == undefined)
    return item()
}
describe("normal", () => {
    // it("cpus", main)
    it("items", item)
})