import {initializeApp} from "firebase-admin/app";
import {FieldValue, getFirestore, Timestamp} from "firebase-admin/firestore";
import {
  Change,
  DocumentSnapshot,
  FirestoreEvent,
  onDocumentWritten,
} from "firebase-functions/v2/firestore";

initializeApp();

const DATABASE_ID = "ai-studio-android-turnolog-83232671-5a5a-4d96-9d57-b3f528b34027";
const REGION = "us-east5";
const AUDIT_COLLECTION = "auditoria_servidor";

const db = getFirestore(DATABASE_ID);

type AuditEntity =
  | "CAIXA"
  | "RUA"
  | "REGISTRO"
  | "MOVIMENTACAO"
  | "PRODUTO"
  | "CATEGORIA"
  | "SETOR";

type AuditEventType =
  | "CRIACAO"
  | "ATUALIZACAO"
  | "ESGOTADO"
  | "TRANSFERENCIA"
  | "EXCLUSAO_LOGICA"
  | "RESTAURACAO"
  | "EXCLUSAO_FISICA";

const IGNORED_DIFF_KEYS = new Set(["atualizadoEm", "criadoEm", "lancadoEm", "encerradoEm", "excluidoEm"]);
const MAX_SNAPSHOT_KEYS = 30;

function sanitizeValue(value: unknown): unknown {
  if (value === null || value === undefined) return null;
  if (typeof value === "string") return value.slice(0, 240);
  if (typeof value === "number" || typeof value === "boolean") return value;
  if (value instanceof Timestamp) return value.toDate().toISOString();
  if (Array.isArray(value)) return value.slice(0, 20).map(sanitizeValue);
  return String(value).slice(0, 120);
}

function sanitizeMap(data: Record<string, unknown> | undefined): Record<string, unknown> {
  if (!data) return {};
  const out: Record<string, unknown> = {};
  for (const [key, val] of Object.entries(data).slice(0, MAX_SNAPSHOT_KEYS)) {
    out[key] = sanitizeValue(val);
  }
  return out;
}

function computeChangedKeys(
  before: Record<string, unknown>,
  after: Record<string, unknown>
): string[] {
  const keys = new Set([...Object.keys(before), ...Object.keys(after)]);
  const changed: string[] = [];
  for (const key of keys) {
    if (IGNORED_DIFF_KEYS.has(key)) continue;
    const prev = JSON.stringify(sanitizeValue(before[key]));
    const next = JSON.stringify(sanitizeValue(after[key]));
    if (prev !== next) changed.push(key);
  }
  return changed;
}

function classifyEvent(
  entity: AuditEntity,
  before?: Record<string, unknown>,
  after?: Record<string, unknown>
): AuditEventType | null {
  if (!before && after) return "CRIACAO";
  if (before && !after) return "EXCLUSAO_FISICA";
  if (!before || !after) return null;

  const wasExcluded = before.excluido === true;
  const isExcluded = after.excluido === true;
  if (!wasExcluded && isExcluded) return "EXCLUSAO_LOGICA";
  if (wasExcluded && !isExcluded) return "RESTAURACAO";

  if (entity === "CAIXA") {
    const prevStatus = String(before.status ?? "ATIVO");
    const nextStatus = String(after.status ?? "ATIVO");
    if (prevStatus !== "ESGOTADO" && nextStatus === "ESGOTADO") return "ESGOTADO";
    if (prevStatus !== "TRANSFERIDO" && nextStatus === "TRANSFERIDO") return "TRANSFERENCIA";
  }

  const changed = computeChangedKeys(before, after);
  if (changed.length === 0) return null;
  return "ATUALIZACAO";
}

function extractActor(
  eventType: AuditEventType,
  before?: Record<string, unknown>,
  after?: Record<string, unknown>
): {autorUid: string; autorNome: string; autorEmail: string} {
  const src = after ?? before ?? {};
  if (eventType === "EXCLUSAO_LOGICA") {
    return {
      autorUid: String(src.excluidoPorUid ?? src.userId ?? ""),
      autorNome: String(src.excluidoPorNome ?? ""),
      autorEmail: String(src.excluidoPorEmail ?? ""),
    };
  }
  if (eventType === "ESGOTADO" || eventType === "TRANSFERENCIA") {
    return {
      autorUid: String(src.encerradoPorUid ?? src.userId ?? ""),
      autorNome: String(src.encerradoPorNome ?? ""),
      autorEmail: String(src.encerradoPorEmail ?? ""),
    };
  }
  return {
    autorUid: String(src.userId ?? ""),
    autorNome: String(src.criadoPorNome ?? src.usuarioNome ?? ""),
    autorEmail: String(src.criadoPorEmail ?? src.usuarioEmail ?? ""),
  };
}

function buildTitle(
  entity: AuditEntity,
  docId: string,
  data: Record<string, unknown>
): string {
  switch (entity) {
  case "CAIXA": {
    const sku = String(data.sku ?? "").trim();
    const desc = String(data.descricao ?? "").trim();
    return [sku, desc].filter(Boolean).join(" • ") || docId;
  }
  case "RUA":
  case "PRODUTO":
  case "CATEGORIA":
  case "SETOR":
    return String(data.nome ?? data.nomeItem ?? docId).trim() || docId;
  case "REGISTRO": {
    const d = String(data.dataReferencia ?? "").trim();
    const t = String(data.turno ?? "").trim();
    const s = String(data.setor ?? "").trim();
    return [d, t, s].filter(Boolean).join(" • ") || docId;
  }
  case "MOVIMENTACAO": {
    const tipo = String(data.tipo ?? "").trim();
    const sku = String(data.sku ?? "").trim();
    const qty = data.quantidade ?? "";
    return `${tipo} ${sku} (${qty} un)`.trim();
  }
  }
}

function buildSummary(
  eventType: AuditEventType,
  entity: AuditEntity,
  before?: Record<string, unknown>,
  after?: Record<string, unknown>
): string {
  const b = before ?? {};
  const a = after ?? {};
  if (eventType === "TRANSFERENCIA") {
    const dest = String(a.ruaDestinoNome ?? a.ruaDestinoId ?? "outra rua");
    return `Palete transferido para ${dest} (origem encerrada sem exclusão física).`;
  }
  if (eventType === "ESGOTADO") {
    const prevQty = Number(b.quantidade ?? 0);
    return `Palete esgotado (de ${prevQty} para 0 un) e mantido no histórico.`;
  }
  if (eventType === "EXCLUSAO_LOGICA") {
    return `${entity} ocultado(a) com segurança (preservado no banco).`;
  }
  if (eventType === "RESTAURACAO") {
    return `${entity} restaurado(a) e visível novamente.`;
  }
  if (eventType === "EXCLUSAO_FISICA") {
    return `ATENÇÃO: ${entity} removido(a) fisicamente do banco de dados.`;
  }
  if (eventType === "CRIACAO") {
    return `${entity} criado(a) no banco de dados.`;
  }
  const changed = computeChangedKeys(b, a);
  return `Campos alterados: ${changed.slice(0, 8).join(", ") || "metadados"}`;
}

async function writeServerAudit(
  event: FirestoreEvent<Change<DocumentSnapshot> | undefined>,
  entity: AuditEntity,
  parentId = "",
  ownerUserId = ""
): Promise<void> {
  const change = event.data;
  if (!change) return;

  const before = change.before.exists ? (change.before.data() as Record<string, unknown>) : undefined;
  const after = change.after.exists ? (change.after.data() as Record<string, unknown>) : undefined;

  const eventType = classifyEvent(entity, before, after);
  if (!eventType) return;

  const ref = change.after.exists ? change.after.ref : change.before.ref;
  const source = after ?? before ?? {};
  const actor = extractActor(eventType, before, after);
  const safeId = event.id.replace(/[^a-zA-Z0-9_-]/g, "_").slice(0, 128);

  // Use event.id as document ID for idempotency across retries
  await db.collection(AUDIT_COLLECTION).doc(safeId).set({
    origem: "SERVIDOR_CLOUD_FUNCTION",
    evento: eventType,
    entidade: entity,
    docId: ref.id,
    docPath: ref.path,
    parentId,
    ownerUserId,
    titulo: buildTitle(entity, ref.id, source).slice(0, 200),
    resumo: buildSummary(eventType, entity, before, after).slice(0, 1000),
    autorUid: actor.autorUid.slice(0, 128),
    autorNome: actor.autorNome.slice(0, 120),
    autorEmail: actor.autorEmail.slice(0, 160),
    antes: sanitizeMap(before),
    depois: sanitizeMap(after),
    criadoEm: FieldValue.serverTimestamp(),
  }, {merge: false});
}

export const auditCaixas = onDocumentWritten(
  {document: "ruas/{ruaId}/caixas/{caixaId}", database: DATABASE_ID, region: REGION},
  (event) => writeServerAudit(event, "CAIXA", event.params.ruaId)
);

export const auditRuas = onDocumentWritten(
  {document: "ruas/{ruaId}", database: DATABASE_ID, region: REGION},
  (event) => writeServerAudit(event, "RUA")
);

export const auditRegistros = onDocumentWritten(
  {document: "users/{userId}/registros_diarios/{registroId}", database: DATABASE_ID, region: REGION},
  (event) => writeServerAudit(event, "REGISTRO", "", event.params.userId)
);

export const auditMovimentacoes = onDocumentWritten(
  {
    document: "users/{userId}/registros_diarios/{registroId}/movimentacoes/{movimentacaoId}",
    database: DATABASE_ID,
    region: REGION,
  },
  (event) => writeServerAudit(event, "MOVIMENTACAO", event.params.registroId, event.params.userId)
);

export const auditProdutos = onDocumentWritten(
  {document: "produtos/{produtoId}", database: DATABASE_ID, region: REGION},
  (event) => writeServerAudit(event, "PRODUTO")
);

export const auditCategorias = onDocumentWritten(
  {document: "categorias/{categoriaId}", database: DATABASE_ID, region: REGION},
  (event) => writeServerAudit(event, "CATEGORIA")
);

export const auditSetores = onDocumentWritten(
  {document: "setores/{setorId}", database: DATABASE_ID, region: REGION},
  (event) => writeServerAudit(event, "SETOR")
);
