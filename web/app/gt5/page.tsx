"use client"

import { H2 } from "@/components/H2"
import type { MultiSegment } from "@/components/MultiProgressBar"
import { MultiProgressBar, MultiProgressLegend } from "@/components/MultiProgressBar"
import GTInfoCard from "@/components/Panel/GTinfo"
import PersistentDataGrid from "@/components/PersistentDataGrid"
import { RContainer } from "@/components/RContainer"
import TinyProcess from "@/components/TinyProcess"
import { useAPI } from "@/data/api"
import BoltIcon from "@mui/icons-material/Bolt"
import DeleteIcon from "@mui/icons-material/Delete"
import HelpIcon from "@mui/icons-material/Help"
import Inventory2Icon from "@mui/icons-material/Inventory2"
import PrecisionManufacturingIcon from "@mui/icons-material/PrecisionManufacturing"
import RadarIcon from "@mui/icons-material/Radar"
import RefreshIcon from "@mui/icons-material/Refresh"
import SettingsIcon from "@mui/icons-material/Settings"
import {
    Box,
    Button,
    Card,
    CardContent,
    Chip,
    CircularProgress,
    FormControl,
    Grid,
    IconButton,
    InputLabel,
    MenuItem,
    Paper,
    Select,
    Stack,
    Switch,
    Typography
} from "@mui/material"
import { keyframes } from "@mui/system"
import type { GridColDef, GridRowSelectionModel } from "@mui/x-data-grid-pro"
import type { GT5BatchError, GT5BatchJobResult, GT5MachineInfo, GT5MachineType } from "@shirokasoke/webapi-sdk"
import { default as LinkC } from "next/link"
import { enqueueSnackbar } from "notistack"
import { useEffect, useMemo, useRef, useState } from "react"
import type { SavedGT5Machine } from "./data"
import { clearSavedMachines, getSavedMachines, removeMachine } from "./data"

interface TypeMeta {
    label: string
    icon: React.ElementType
    color: "primary" | "success" | "warning" | "info" | "error" | "secondary"
}

const TYPE_META: Record<GT5MachineType, TypeMeta> = {
    MULTIBLOCK: { label: "多方块结构", icon: PrecisionManufacturingIcon, color: "primary" },
    SINGLE: { label: "单方块机器", icon: SettingsIcon, color: "info" },
    GENERATOR: { label: "单方块发电机", icon: BoltIcon, color: "warning" },
    HATCH: { label: "仓室", icon: Inventory2Icon, color: "secondary" },
    UNKNOWN: { label: "未知", icon: HelpIcon, color: "error" },
}

const TYPE_ORDER: GT5MachineType[] = ["MULTIBLOCK", "SINGLE", "GENERATOR", "HATCH", "UNKNOWN"]
type MachineStatus = "running" | "maintenance" | "error" | "stop" | "idle"
/** 状态顺序：图例、进度条分段与列筛选共用 */
const STATUS_ORDER: MachineStatus[] = ["running", "stop", "maintenance", "error", "idle"]
const STATUS_COLORS: Record<MachineStatus, string> = {
    running: "success.main",
    maintenance: "warning.main",
    error: "error.main",
    stop: "info.main",
    idle: "text.disabled",
}
const STATUS_LABELS: Record<MachineStatus, string> = {
    running: "运行中",
    maintenance: "需要维护",
    error: "错误",
    stop: "暂停",
    idle: "空闲",
}
const STATUS_CHIP_COLOR: Record<MachineStatus, "success" | "info" | "warning" | "error" | "default"> = {
    running: "success",
    maintenance: "warning",
    error: "error",
    stop: "info",
    idle: "default",
}

// CRT 扫描线故障效果：静态扫描线 + 快速闪烁 + 下移的高亮扫描束
const crtFlicker = keyframes`
  0%, 100% { opacity: 0; }
  50% { opacity: 1; }
`
// 束高 50%：-100% 时束底恰在卡片顶边(消失)，200% 时束顶恰在卡片底边(消失)
// 两端均在可视区外，循环重置不可见 → 无缝
const crtBeam = keyframes`
  0% { transform: translateY(-100%); }
  100% { transform: translateY(200%); }
`

export type GT5Row = GT5MachineInfo & { id: string; status: MachineStatus; }

const MACHINE_COLUMNS: GridColDef<GT5Row>[] = [
    {
        field: "id",
        headerName: "坐标",
        width: 180,
        filterable: true,
    },
    {
        field: "localName",
        headerName: "机器名称",
        flex: 1,
        minWidth: 160,
        filterable: true,
        valueGetter: (_v, row) => row.localName || "-",
    },
    {
        field: "machineType",
        headerName: "类型",
        width: 120,
        filterable: true,
        type: "singleSelect",
        valueOptions: Object.keys(TYPE_META),
        renderCell: (params) => TYPE_META[params.row.machineType]?.label ?? params.row.machineType,
    },
    {
        field: "status",
        headerName: "状态",
        width: 120,
        filterable: true,
        type: "singleSelect",
        valueOptions: STATUS_ORDER,
        renderCell: (params) => (
            <Chip size="small" variant={params.row.status === "idle" ? "outlined" : "filled"}
                color={STATUS_CHIP_COLOR[params.row.status]}
                label={STATUS_LABELS[params.row.status]}
            />
        ),
    },
    {
        field: "euPct",
        headerName: "储能",
        width: 160,
        type: "number",
        filterable: true,
        valueGetter: (_v, row) => {
            if (row.state.storedEU != 0 && row.state.euCapacity != 0) { return (row.state.storedEU / row.state.euCapacity) * 100 }
            switch (row.machineType) {
                case "MULTIBLOCK":
                    return row.multi.maxEnergy > 0 ? (row.multi.storedEnergy / row.multi.maxEnergy) * 100 : null
                case "GENERATOR":
                    return row.generator.maxEUStore > 0 ? (row.generator.storedEU / row.generator.maxEUStore) * 100 : null
                default:
                    return null
            }
        },
        renderCell: (params) => {
            if (params.value == null) return <Typography variant="caption" color="textSecondary">无</Typography>
            return <TinyProcess value={params.value} color={params.value < 10 ? "error" : params.value < 30 ? "warning" : "primary"} />
        }
    },
    {
        field: "progress",
        headerName: "进度",
        width: 150,
        type: "number",
        filterable: true,
        valueGetter: (_v, row) => {
            switch (row.machineType) {
                case "MULTIBLOCK":
                    return row.multi.maxProgressTime > 0 ? (row.multi.progressTime / row.multi.maxProgressTime) * 100 : null
                case "SINGLE":
                    return row.single.maxProgressTime > 0 ? (row.single.progressTime / row.single.maxProgressTime) * 100 : null
                default:
                    return null
            }
        },
        renderCell: (params) => {
            if (params.value == null) return <Typography variant="caption" color="textSecondary">空闲</Typography>
            return <TinyProcess value={params.value} color="success" />
        },
    },
    {
        field: "shutDownReason",
        headerName: "停机原因",
        width: 200,
        filterable: true,
        valueGetter: (_v, row) => {
            if (!row.state.wasShutdown) return "-"
            // displayString 为空 = NONE 原因（用户主动暂停），无故障描述而非未知
            return row.state.lastShutDownReason?.displayString || "手动暂停"
        },
    },
]

function machineStatus(m: GT5MachineInfo): MachineStatus {
    if (m.state.wasShutdown && m.state.lastShutDownReason?.wasCritical) return "error"
    if (m.machineType === "MULTIBLOCK" && m.multi) {
        const mt = m.multi.maintenance
        if (!mt.wrench || !mt.screwdriver || !mt.softMallet || !mt.hardHammer || !mt.solderingTool || !mt.crowbar) {
            return "maintenance"
        }
    }
    if (m.state.isActive) return "running"
    // 停机但无具体故障描述 = NONE 原因，即用户主动暂停
    if (m.state.wasShutdown && !m.state.lastShutDownReason?.displayString) return "stop"
    // isAllowedToWork=false 但无停机原因 = 用户用软锤手动关闭，非故障
    if (!m.state.isAllowedToWork) return "stop"
    // - 其余非关键原因（结构不完整/无转子/风力不足等）仍需人工处理
    if (m.state.wasShutdown) return "maintenance"
    return "idle"
}

function statusSegments(counts: Record<MachineStatus, number>): MultiSegment[] {
    return STATUS_ORDER.map((s) => ({
        value: counts[s],
        color: STATUS_COLORS[s],
        label: STATUS_LABELS[s],
    }))
}

function countByStatus(machines: GT5Row[]): Record<MachineStatus, number> {
    const counts: Record<MachineStatus, number> = { running: 0, maintenance: 0, error: 0, idle: 0, stop: 0 }
    for (const m of machines) counts[m.status]++
    return counts
}

export default function GT5Page() {
    const api = useAPI()
    const [machines, setMachines] = useState<SavedGT5Machine[]>([])
    const [liveMachines, setLiveMachines] = useState<GT5Row[]>([])
    const [fetchErrors, setFetchErrors] = useState<GT5BatchError[]>([])
    const [errorsTruncated, setErrorsTruncated] = useState(0)
    const [loaded, setLoaded] = useState(false)
    const [rowSelection, setRowSelection] = useState<GridRowSelectionModel>({ type: "include", ids: new Set() })

    useEffect(() => {
        setMachines(getSavedMachines())
        setLoaded(true)
    }, [])

    const counts = TYPE_ORDER.map((t) => ({
        type: t,
        count: machines.filter((m) => m.machineType === t).length,
    }))
    const [refreshSec, setRefreshSec] = useState<number>(5)
    const batchID = useRef("")
    const applyJob = (job: GT5BatchJobResult) => {
        batchID.current = job.id
        setLiveMachines(job.machines?.map((i): GT5Row => ({
            ...i,
            id: `(${i.x}, ${i.y}, ${i.z}) [${i.dimension}]`,
            status: machineStatus(i)
        })) ?? [])
        const errors = job.errors ?? []
        console.warn("[GT5] 数据获取失败的坐标:", errors)
        setFetchErrors(errors)
        setErrorsTruncated(job.errorsTruncated ?? 0)
    }
    const fetchMachine = async () => {
        if (machines.length > 0 && api) {
            let job
            if (batchID.current) {
                await api.rerunGT5Batch({ id: batchID.current }).catch((e) => enqueueSnackbar(`${e}`, { variant: "error" }))
                job = await api.waitForGT5BatchJob(batchID.current)
            } else {
                const req = machines.filter(i => ["MULTIBLOCK", "SINGLE", "GENERATOR"].includes(i.machineType)).map(i => ({ x: i.x, y: i.y, z: i.z, dimension: i.dimension }))
                const t = await api.submitGT5Batch(req)
                batchID.current = t.id
                job = await api.waitForGT5BatchJob(t.id)
            }
            applyJob(job)
        }
    }

    const fetchMachineSSE = async () => {
        if (machines.length > 0 && api) {
            const req = machines.filter(i => ["MULTIBLOCK", "SINGLE", "GENERATOR"].includes(i.machineType)).map(i => ({ x: i.x, y: i.y, z: i.z, dimension: i.dimension }))
            const sse = api.gt5BatchSseCallback(req, (job) => applyJob(job), (e) => { enqueueSnackbar(`${e}`, { variant: "error" }) }, { interval: refreshSec })
            return () => sse.abort()
        }
    }

    const removeErrorMachines = (targets: GT5BatchError[]) => {
        if (targets.length === 0) return
        for (const t of targets) removeMachine(t.x, t.y, t.z, t.dimension)
        // 坐标列表已变化，下次请求需要重新提交任务而不是复用旧任务
        batchID.current = ""
        setMachines(getSavedMachines())
        const remaining = fetchErrors.filter((e) => !targets.some((t) => t.x === e.x && t.y === e.y && t.z === e.z && t.dimension === e.dimension))
        setFetchErrors(remaining)
        if (remaining.length === 0) setErrorsTruncated(0)
        enqueueSnackbar(`已移除 ${targets.length} 个坐标`, { variant: "success" })
    }

    const doAction = async (target: GT5Row, action: "start" | "stop") => {
        if (!api) return
        try {
            const result = await api.setGT5MachineStatus({ x: target.x, y: target.y, z: target.z, dim: target.dimension, action })
            const verb = action === "start" ? "启动" : "暂停"
            if (result.changed === false) {
                enqueueSnackbar(`${target.localName} 已处于${verb}状态`, { variant: "info" })
            } else {
                enqueueSnackbar(`${target.localName} 已${verb}, 状态将延后更新`, { variant: "success" })
            }
        } catch (e) {
            enqueueSnackbar(e instanceof Error ? e.message : "操作失败", { variant: "error" })
        } finally { }
    }

    // 列定义必须保持引用稳定，如果每次渲染新建 columns 数组会让它用 props 重建内部列状态
    const doActionRef = useRef(doAction)
    doActionRef.current = doAction
    const columns = useMemo<GridColDef<GT5Row>[]>(() => {
        // 开关列紧随「状态」列之后
        const cols = MACHINE_COLUMNS.map((i) => ({ ...i, align: "center" as const, headerAlign: "center" as const }))
        const statusIndex = cols.findIndex((c) => c.field === "status")
        cols.splice(statusIndex < 0 ? cols.length : statusIndex + 1, 0, {
            field: "switch",
            headerName: "开关",
            width: 90,
            type: "boolean",
            align: "center",
            headerAlign: "center",
            valueGetter: (_v, row) => row.state.isAllowedToWork,
            renderCell: (params) => (
                <Switch size="small" color="success" checked={params.row.state.isAllowedToWork}
                    onChange={() => doActionRef.current(params.row, params.row.state.isAllowedToWork ? "stop" : "start")} />
            ),
        })
        return cols
    }, [])

    let cleanup: (() => void)[] = []
    useEffect(() => {
        api?.checkSSE().then((r) => {
            if (r) {
                fetchMachineSSE().then(r => { if (r) cleanup.push(r) })
            } else {
                fetchMachine()
                let id = setInterval(() => fetchMachine().catch((e) => enqueueSnackbar(`${e}`, { variant: "error" })), refreshSec * 1000)
                cleanup.push(() => clearInterval(id))
            }
        })
        return () => { while (cleanup.length > 0) { cleanup.pop()?.() } }
    }, [machines.length, refreshSec])

    if (!api) {
        return (
            <RContainer sx={{ pt: 10, textAlign: "center" }}>
                <CircularProgress size={80} />
                <Typography sx={{ mt: 2 }}>正在初始化 API...</Typography>
            </RContainer>
        )
    }

    return (
        <RContainer>
            <H2>GT5 机器管理</H2>
            <Stack spacing={2} direction="row" useFlexGap sx={{ p: 3, flexWrap: 'wrap', justifyContent: 'center' }}>
                <Button variant="contained" color="primary" startIcon={<RadarIcon />}
                    LinkComponent={LinkC} href={`/gt5/scan`}>扫描GT设备</Button>
                <IconButton onClick={fetchMachine} title="手动刷新">
                    <RefreshIcon />
                </IconButton>
                <FormControl size="small" sx={{ minWidth: 140 }}>
                    <InputLabel>自动刷新</InputLabel>
                    <Select value={refreshSec} label="自动刷新" onChange={(e) => setRefreshSec(Number(e.target.value))}>
                        <MenuItem value={0}>关闭</MenuItem>
                        <MenuItem value={1}>1 秒</MenuItem>
                        <MenuItem value={5}>5 秒</MenuItem>
                        <MenuItem value={10}>10 秒</MenuItem>
                        <MenuItem value={30}>30 秒</MenuItem>
                        <MenuItem value={60}>1 分钟</MenuItem>
                        <MenuItem value={300}>5 分钟</MenuItem>
                    </Select>
                </FormControl>
                <Button variant="outlined" color="error" disabled={machines.length === 0}
                    startIcon={<DeleteIcon />} onClick={() => {
                        clearSavedMachines()
                        batchID.current = ""
                        setMachines(getSavedMachines())
                        setFetchErrors([])
                        setErrorsTruncated(0)
                        enqueueSnackbar("已清空所有设备数据", { variant: "success" })
                    }}>清空数据</Button>
            </Stack>
            <Box sx={{ m: { xs: 0, sm: 1 }, px: { xs: 0, sm: 2 }, py: 1 }}>
                {!loaded ? (
                    <Box sx={{ textAlign: "center", py: 3 }}>
                        <CircularProgress />
                    </Box>
                ) : machines.length === 0 ? (
                    <Typography color="warning" sx={{ textAlign: "center", py: 4 }}>
                        暂无设备数据
                    </Typography>
                ) : <>
                    {fetchErrors.length > 0 && (
                        <Button fullWidth size="large" variant="outlined" color="error"
                            startIcon={<DeleteIcon />} sx={{ mb: 2 }}
                            onClick={() => removeErrorMachines(fetchErrors)}>
                            数据获取失败（{fetchErrors.length + errorsTruncated} 个坐标），点击移除
                        </Button>
                    )}
                    <MultiProgressLegend
                        segments={STATUS_ORDER.map((s, i) => ({
                            value: i === 0 ? 1 : 0,
                            color: STATUS_COLORS[s],
                            label: STATUS_LABELS[s],
                        }))}
                        sx={{ justifyContent: "center", mb: 2 }}
                    />
                    <Grid container spacing={2}>
                        {counts.map(({ type, count }) => {
                            const meta = TYPE_META[type]
                            const Icon = meta.icon
                            const live = liveMachines.filter(m => m.machineType === type)
                            const sc = countByStatus(live)
                            return (
                                <Grid key={type} size={{ xs: 6, sm: 4, md: 4 }}>
                                    <Card sx={{
                                        textAlign: "center",
                                        transition: "transform 0.2s ease, box-shadow 0.2s ease, border-color 0.3s ease",
                                        "&:hover": {
                                            transform: "translateY(-4px)",
                                            boxShadow: 6,
                                        },
                                        ...(sc.error > 0 && {
                                            position: "relative",
                                            overflow: "hidden",
                                            borderColor: (e) => e.palette.error.main,
                                            // 静态扫描线 + 闪烁
                                            "&::before": {
                                                content: '""',
                                                position: "absolute",
                                                inset: 0,
                                                pointerEvents: "none",
                                                zIndex: 1,
                                                backgroundImage: `repeating-linear-gradient(
                                                    0deg,
                                                    rgba(211,47,47,0.20) 0px,
                                                    rgba(211,47,47,0.20) 1px,
                                                    transparent 1px,
                                                    transparent 3px
                                                )`,
                                                animation: `${crtFlicker} 2s infinite`,
                                            },
                                            // 向下扫掠的高亮扫描束
                                            "&::after": {
                                                content: '""',
                                                position: "absolute",
                                                top: 0,
                                                left: 0,
                                                right: 0,
                                                height: "50%",
                                                pointerEvents: "none",
                                                zIndex: 2,
                                                background: `linear-gradient(
                                                    to bottom,
                                                    transparent 0%,
                                                    transparent 35%,
                                                    rgba(211,47,47,0.4) 50%,
                                                    transparent 65%,
                                                    transparent 100%
                                                )`,
                                                animation: `${crtBeam} 2.6s linear infinite`,
                                            },
                                        }),
                                    }}>
                                        <MultiProgressBar segments={statusSegments(sc)} />
                                        <CardContent>
                                            <Icon color={meta.color} sx={{
                                                fontSize: 40,
                                                transition: "transform 0.3s ease",
                                                "&:hover": { transform: "scale(1.15)" },
                                            }} />
                                            <Typography variant="h4">
                                                {count}
                                            </Typography>
                                            <Typography variant="body2" color="textPrimary">
                                                {meta.label}
                                            </Typography>
                                            {live.length > 0 && (
                                                <Typography variant="caption" color={sc.error ? "error" : "textSecondary"} component="div" sx={{ mt: 0.5 }}>
                                                    运行 {sc.running} · 暂停 {sc.stop} · 维护 {sc.maintenance} · 错误 {sc.error} · 空闲 {sc.idle}
                                                </Typography>
                                            )}
                                        </CardContent>
                                    </Card>
                                </Grid>
                            )
                        })}
                    </Grid>
                    <Paper sx={{ mt: 3, height: "100vh", width: 1 }}>
                        <PersistentDataGrid
                            storageKey="gt5"
                            rows={liveMachines}
                            columns={columns}
                            getRowId={(row) => row.id}
                            loading={liveMachines.length == 0}
                            checkboxSelection
                            disableMemo
                            rowSelectionModel={rowSelection}
                            onRowSelectionModelChange={setRowSelection}
                            pageSizeOptions={[10, 25, 50, 100]}
                            initialState={{
                                pagination: { paginationModel: { pageSize: 25 } },
                            }}
                            slots={{ pagination: undefined }}
                            slotProps={{
                                loadingOverlay: {
                                    variant: "skeleton",
                                    noRowsVariant: "skeleton",
                                },
                            }} />
                    </Paper>
                    <Grid container spacing={{ xs: 1.5, md: 2 }} sx={{ mt: 1 }}>
                        {Array.from(rowSelection.ids).map((id) => {
                            const machine = liveMachines.find(m => m.id === id)
                            return machine ? <Grid key={id} size={{ xs: 12, lg: 6 }}>
                                <GTInfoCard machine={machine} />
                            </Grid> : null
                        })}
                    </Grid>
                </>}
            </Box>
        </RContainer>
    )
}
