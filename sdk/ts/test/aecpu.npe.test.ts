/// <reference types="node" />
import { WebApiClient, WebApiError } from "../src/client";
import type { AECraftingTaskBody } from "../src/types";

/**
 * /ae/cpu/task 并发 NPE 风险测试, 可能会导致内存暴涨甚至 OOM。
 */
const api = new WebApiClient({ baseUrl: "http://localhost:40002" });

const coords = { x: 110, y: 94, z: 205, dimension: 0 };

/** 每个物品的请求次数 */
const ROUNDS = 64;
/** 并发数 */
const CONCURRENCY = 16;
/** 单次请求间隔 (ms)，避免频率过高 */
const INTERVAL_MS = 500;
/** 使用大数量触发 simulation 失败路径，只做合成计算，不真正占用 CPU */
const COUNT = 1_000_000;

/** 手动指定的待测物品（选合成计算快、配方简单的物品） */
const targets: Array<{ name: string; body: AECraftingTaskBody }> = [
    { name: "蓝色合金锭", body: { id: 7638, Damage: 11309, Count: COUNT } },
    { name: "钢锭", body: { id: 7638, Damage: 11305, Count: COUNT } },
    { name: "退火铜螺栓", body: { id: 7638, Damage: 26345, Count: COUNT } },
];

const sleep = (ms: number) => new Promise(resolve => setTimeout(resolve, ms));

const isSimulationFailed = (error: unknown): boolean =>
    error instanceof WebApiError &&
    error.status === 500 &&
    error.message.startsWith("Failed to simulate job");

let unexpectedCount = 0;

async function testTarget(target: { name: string; body: AECraftingTaskBody }) {
    console.log(`[target] ${target.name}`);
    let next = 0;

    const worker = async () => {
        while (next < ROUNDS) {
            const index = next++;
            const start = Date.now();
            try {
                await api.aeCraft({ ...coords, detail: "none" }, target.body);
                console.log(`  #${index} success (${Date.now() - start}ms)`);
            } catch (error) {
                if (isSimulationFailed(error)) {
                    console.log(`  #${index} simulation failed (${Date.now() - start}ms)`);
                } else {
                    unexpectedCount++;
                    console.error(`  #${index} UNEXPECTED:`, error);
                }
            }
            await sleep(INTERVAL_MS);
        }
    };

    await Promise.all(Array.from({ length: CONCURRENCY }, () => worker()));
}

async function main() {
    for (const target of targets) {
        await testTarget(target);
    }

    // 压测结束后确认服务端仍然存活
    try {
        await api.aeCPUs(coords);
    } catch (error) {
        unexpectedCount++;
        console.error("[post-check] aeCPUs failed:", error);
    }

    if (unexpectedCount > 0) {
        console.error(`RESULT: FAIL - ${unexpectedCount} 个异常响应`);
        process.exitCode = 1;
    } else {
        console.log("RESULT: PASS");
    }
}

main().catch(error => {
    console.error("[fatal]", error);
    process.exitCode = 1;
});
