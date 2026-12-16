<script lang="ts">
    import { onMount } from "svelte";
    import FormWindow from "$lib/components/formWindow/formWindow.svelte";
    import StatusBadge, { type BadgeTone } from "$lib/components/statusBadge/statusBadge.svelte";
    import ReportGeneratorCard from "./reportGeneratorCard.svelte";
    import ReportKpiSummary from "./reportKpiSummary.svelte";
    import { getBatches, type ProductionBatch } from "$lib/api/batches";
    import { getFields, type VineyardField } from "$lib/api/fields";
    import {
        downloadServerReportPdf,
        generateReport,
        type GeneratedReport,
    } from "$lib/api/reports";
    import {
        formatReportAsCsv,
        type ReportParameters,
        type ReportType,
    } from "$lib/functions/reportCalculators";
    import { session } from "$lib/stores/session.svelte";

    const SHORT_CATEGORY_LABELS: Record<ReportType, { label: string; tone: BadgeTone }> = {
        PRODUCTION_EFFICIENCY: { label: "Efficiency", tone: "primary" },
        GRAPEVINE_DIVERSITY: { label: "Grape diversity", tone: "secondary" },
        VINEYARD_OPERATIONS: { label: "Operations", tone: "neutral" },
        HISTORICAL_TRENDS: { label: "Historical trend", tone: "dark" },
    };

    let fields = $state<VineyardField[]>([]);
    let batches = $state<ProductionBatch[]>([]);
    let loading = $state(true);

    let generating = $state(false);
    let generateError = $state("");
    let currentReport = $state<GeneratedReport | null>(null);
    let generatedModalReport = $state<GeneratedReport | null>(null);
    let downloadingPdf = $state(false);

    const isOwner = $derived(Boolean(session.user?.roles?.includes("OWNER")));

    const loadFilters = async () => {
        loading = true;
        try {
            const [loadedFields, loadedBatches] = await Promise.all([
                getFields().catch(() => []),
                getBatches().catch(() => []),
            ]);
            fields = loadedFields;
            batches = loadedBatches;
        } finally {
            loading = false;
        }
    };

    onMount(() => {
        if (!session.user?.roles?.includes("OWNER")) {
            loading = false;
            return;
        }
        void loadFilters();
    });

    const handleGenerate = async (params: ReportParameters) => {
        if (generating) {
            return;
        }
        generating = true;
        generateError = "";
        try {
            const created = await generateReport(params, session.user?.email ?? null);
            currentReport = created;
            generatedModalReport = created;
        } catch (error) {
            currentReport = null;
            generateError =
                error instanceof Error ? error.message : "Could not generate report.";
        } finally {
            generating = false;
        }
    };

    const exportReportCsv = (report: GeneratedReport) => {
        const csv = formatReportAsCsv(
            report.title,
            report.startDate,
            report.endDate,
            report.content,
        );
        const blob = new Blob([csv], { type: "text/csv;charset=utf-8;" });
        const url = URL.createObjectURL(blob);
        const anchor = document.createElement("a");
        const slug = report.type.toLowerCase().replace(/_/g, "-");
        anchor.href = url;
        anchor.download = `${slug}-${report.startDate}-to-${report.endDate}.csv`;
        document.body.appendChild(anchor);
        anchor.click();
        anchor.remove();
        URL.revokeObjectURL(url);
    };

    const downloadReportPdf = async (report: GeneratedReport) => {
        if (downloadingPdf) {
            return;
        }
        downloadingPdf = true;
        generateError = "";
        try {
            const slug = report.type.toLowerCase().replace(/_/g, "-");
            await downloadServerReportPdf(
                report.parameters,
                `${slug}-${report.startDate}-to-${report.endDate}.pdf`,
            );
        } catch (error) {
            generateError =
                error instanceof Error ? error.message : "Could not download report PDF.";
        } finally {
            downloadingPdf = false;
        }
    };

    const printReport = () => {
        if (typeof window !== "undefined" && typeof window.print === "function") {
            window.print();
        }
    };
</script>

<div class="flex flex-col gap-4">
    {#if !isOwner}
        <p class="rounded-xl border border-[#d9cbbd] bg-[#fbf7f2] px-4 py-3 text-sm text-[#3f2e22]">
            Only the organisation owner can generate and view vineyard reports.
        </p>
    {:else}
        <ReportGeneratorCard
            {fields}
            {batches}
            {generating}
            error={generateError}
            onClearError={() => {
                generateError = "";
            }}
            onGenerate={handleGenerate}
        />

        {#if loading}
            <p class="text-sm text-zinc-700">Loading report filters...</p>
        {:else if currentReport}
            {@const category = SHORT_CATEGORY_LABELS[currentReport.type]}
            <section
                class="flex flex-col gap-4 rounded-xl border border-[#d9cbbd] bg-[#fbf7f2] p-5 shadow-sm"
                aria-label="Generated report"
            >
                <div class="flex flex-col gap-3 border-b border-[#e4d8cb] pb-4 sm:flex-row sm:items-start sm:justify-between">
                    <div class="flex flex-col gap-1.5">
                        <div class="flex flex-wrap items-center gap-2">
                            <h2 class="text-lg font-semibold text-[#3f2e22]">
                                {currentReport.title}
                            </h2>
                            <StatusBadge label={category.label} tone={category.tone} />
                        </div>
                        <p class="text-sm text-zinc-600">
                            Period {currentReport.startDate} – {currentReport.endDate}
                        </p>
                    </div>
                    <div class="flex flex-wrap items-center gap-2">
                        <button
                            type="button"
                            disabled={downloadingPdf}
                            onclick={() => void downloadReportPdf(currentReport)}
                            class="inline-flex h-10 cursor-pointer items-center gap-1.5 rounded-lg bg-[#3f2e22] px-3 text-sm font-medium text-white shadow-sm transition-colors hover:bg-[#5a4230] disabled:cursor-not-allowed disabled:opacity-50"
                        >
                            {downloadingPdf ? "PDF..." : "Download PDF"}
                        </button>
                        <button
                            type="button"
                            onclick={() => exportReportCsv(currentReport)}
                            class="inline-flex h-10 cursor-pointer items-center gap-1.5 rounded-lg bg-[#6b4f3a] px-3 text-sm font-medium text-white shadow-sm transition-colors hover:bg-[#5a4230]"
                        >
                            Export CSV
                        </button>
                        <button
                            type="button"
                            onclick={printReport}
                            class="inline-flex h-10 cursor-pointer items-center gap-1.5 rounded-lg bg-[#8c735c] px-3 text-sm font-medium text-white shadow-sm transition-colors hover:bg-[#755f4b]"
                        >
                            Print
                        </button>
                    </div>
                </div>

                <ReportKpiSummary content={currentReport.content} />
            </section>
        {:else}
            <p class="rounded-xl border border-dashed border-[#d9cbbd] bg-[#fbf7f2] px-4 py-6 text-center text-sm text-zinc-600">
                Choose parameters above to generate a report. Results are available for download
                only and are not saved.
            </p>
        {/if}
    {/if}
</div>

{#if generatedModalReport}
    {@const recipientEmail =
        generatedModalReport.emailQueuedTo ?? session.user?.email ?? "the organisation owner"}
    <FormWindow
        title="Report generated"
        showBreadcrumbs={false}
        showActions={false}
        onClose={() => (generatedModalReport = null)}
    >
        <div class="flex flex-col gap-5">
            <p class="text-base leading-relaxed text-zinc-800">
                Report has been generated. You can download PDF or CSV below. Email delivery to
                {recipientEmail} is queued (pending backend mail endpoint).
            </p>
            <div class="flex justify-end">
                <button
                    type="button"
                    onclick={() => (generatedModalReport = null)}
                    class="inline-flex h-11 min-w-28 cursor-pointer items-center justify-center rounded-xl bg-[#6b4f3a] px-6 text-sm font-semibold text-white shadow-sm transition-colors hover:bg-[#5a4230]"
                >
                    OK
                </button>
            </div>
        </div>
    </FormWindow>
{/if}
