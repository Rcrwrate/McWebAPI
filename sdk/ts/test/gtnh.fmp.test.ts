/// <reference types="node" />
import assert from "node:assert";
import { describe, it } from "node:test";

import { WebApiClient } from "../src/client";
import * as v from "../src/validators";
import Joi from "joi";

const api = new WebApiClient({ baseUrl: "http://localhost:40002" });

(async () => {
    // /?x=110&y=94&z=205
    const x = 110
    const y = 94
    const z = 205
    const dimension = 0
    //@ts-ignore
    const r = await api.aeNodes({ x, y, z, dimension })
    console.log(r.filter(i => i.location?.x == x && i.location?.y == y))
})()