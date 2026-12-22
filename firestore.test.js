const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const DATABASE_ID = "ai-studio-android-turnolog-83232671-5a5a-4d96-9d57-b3f528b34027";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

async function seedAccount(uid, overrides = {}) {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const bypassDb = context.firestore();
    await bypassDb.doc(`contas_conectadas/${uid}`).set({
      userId: uid,
      nome: overrides.nome || uid,
      email: overrides.email || `${uid}@test.com`,
      cargo: overrides.cargo || "USUARIO",
      ultimoAcessoEm: new Date(Date.now() - 2000),
      ...(overrides.omitStatusAcesso
        ? {}
        : { statusAcesso: overrides.statusAcesso || "AUTORIZADO" }),
    });
  });
}

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
    await seedAccount(ALICE_UID, { nome: "Alice", email: "alice@test.com" });
    await seedAccount(BOB_UID, { nome: "Bob", email: "bob@test.com" });
  }
});

function getFirestoreForUser(uid) {
  const ctx = uid ? testEnv.authenticatedContext(uid) : testEnv.unauthenticatedContext();
  return ctx.firestore();
}

test("Unauthenticated user cannot read or write registros_diarios", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection(`users/${ALICE_UID}/registros_diarios`).get());
  await assertFails(
    db.collection(`users/${ALICE_UID}/registros_diarios`).doc("reg_1").set({
      userId: ALICE_UID,
      dataReferencia: "2026-11-15",
      turno: "1º Turno",
      setor: "Despaletização",
      criadoEm: new Date(),
      atualizadoEm: new Date(),
    })
  );
});

test("Owner can create and read RegistroDiario even with zero movimentacoes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const regRef = aliceDb.doc(`users/${ALICE_UID}/registros_diarios/reg_001`);
  await assertSucceeds(
    regRef.set({
      userId: ALICE_UID,
      dataReferencia: "2026-11-15",
      turno: "1º Turno",
      setor: "Despaletização",
      criadoEm: new Date(),
      atualizadoEm: new Date(),
    })
  );
  await assertSucceeds(regRef.get());
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/registros_diarios`).get());
});

test("Rejects RegistroDiario with invalid turno or ghost field (Shadow Update)", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/registros_diarios/reg_bad_turno`).set({
      userId: ALICE_UID,
      dataReferencia: "2026-11-15",
      turno: "3º Turno",
      setor: "Despaletização",
      criadoEm: new Date(),
      atualizadoEm: new Date(),
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/registros_diarios/reg_ghost`).set({
      userId: ALICE_UID,
      dataReferencia: "2026-11-15",
      turno: "1º Turno",
      setor: "Despaletização",
      criadoEm: new Date(),
      atualizadoEm: new Date(),
      isAdmin: true,
    })
  );
});

test("Cross-user access to RegistroDiario and Movimentacao is denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    await adminDb.doc(`users/${ALICE_UID}/registros_diarios/reg_alice`).set({
      userId: ALICE_UID,
      dataReferencia: "2026-11-15",
      turno: "2º Turno",
      setor: "Encaixotamento",
      criadoEm: new Date(),
      atualizadoEm: new Date(),
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.doc(`users/${ALICE_UID}/registros_diarios/reg_alice`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/registros_diarios`).get());
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/registros_diarios/reg_alice/movimentacoes/mov_bob`).set({
      userId: BOB_UID,
      registroDiarioId: "reg_alice",
      tipo: "SAIDA",
      sku: "SKU-100",
      descricao: "Caixa Papelão",
      lote: "L2026A",
      quantidade: 50,
      numeroPaletes: 2,
      lancadoEm: new Date(),
    })
  );
});

test("Owner can add SAIDA and RETORNO movimentacoes inside the same RegistroDiario", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const regRef = aliceDb.doc(`users/${ALICE_UID}/registros_diarios/reg_shared`);
  await assertSucceeds(
    regRef.set({
      userId: ALICE_UID,
      dataReferencia: "2026-11-15",
      turno: "1º Turno",
      setor: "Despaletização",
      criadoEm: new Date(),
      atualizadoEm: new Date(),
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/registros_diarios/reg_shared/movimentacoes/mov_1`).set({
      userId: ALICE_UID,
      registroDiarioId: "reg_shared",
      tipo: "SAIDA",
      sku: "SKU-901",
      descricao: "Garrafa PET 500ml",
      lote: "LT-01",
      quantidade: 120,
      numeroPaletes: 3,
      lancadoEm: new Date(),
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/registros_diarios/reg_shared/movimentacoes/mov_2`).set({
      userId: ALICE_UID,
      registroDiarioId: "reg_shared",
      tipo: "RETORNO",
      sku: "SKU-901",
      descricao: "Garrafa PET 500ml",
      lote: "LT-01",
      quantidade: 20,
      numeroPaletes: 1,
      lancadoEm: new Date(),
    })
  );

  // Lote opcional: item sem lote (lote vazio "") deve ser permitido
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/registros_diarios/reg_shared/movimentacoes/mov_sem_lote`).set({
      userId: ALICE_UID,
      registroDiarioId: "reg_shared",
      tipo: "SAIDA",
      sku: "SKU-902",
      descricao: "Filme Stretch",
      lote: "",
      quantidade: 5,
      numeroPaletes: 1,
      lancadoEm: new Date(),
    })
  );

  // Orphan movimentacao without parent RegistroDiario must fail
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/registros_diarios/non_existent/movimentacoes/mov_orphan`).set({
      userId: ALICE_UID,
      registroDiarioId: "non_existent",
      tipo: "SAIDA",
      sku: "SKU-901",
      descricao: "Garrafa PET 500ml",
      lote: "LT-01",
      quantidade: 10,
      numeroPaletes: 1,
      lancadoEm: new Date(),
    })
  );
});

test("Owner can create and list custom setores, but cannot spoof userId", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/setores/setor_1`).set({
      userId: ALICE_UID,
      nome: "Paletização",
      criadoEm: new Date(),
    })
  );
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/setores`).get());
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/setores/setor_2`).set({
      userId: BOB_UID,
      nome: "Expedição",
      criadoEm: new Date(),
    })
  );
});

test("Unauthenticated user denied on global /produtos; any signed-in user can read, create, edit, and delete while creator metadata stays immutable", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const prodRefAlice = aliceDb.doc("produtos/prod_global_1");

  // Unauthenticated reads/writes must fail
  await assertFails(unauthDb.collection("produtos").get());
  await assertFails(unauthDb.doc("produtos/prod_global_1").get());
  await assertFails(
    unauthDb.doc("produtos/prod_unauth").set({
      userId: ALICE_UID,
      sku: "0001",
      nomeItem: "Proibido",
      criadoPorNome: "Anon",
      criadoPorEmail: "anon@test.com",
      criadoEm: new Date(),
      atualizadoEm: new Date(),
    })
  );

  // Alice creates a global product with creator metadata
  await assertSucceeds(
    prodRefAlice.set({
      userId: ALICE_UID,
      sku: "12345",
      nomeItem: "Produto Global A",
      criadoPorNome: "Alice Silva",
      criadoPorEmail: "alice@test.com",
      criadoEm: new Date(),
      atualizadoEm: new Date(),
    })
  );

  // Bob (another connected account) can read and list the global catalog
  await assertSucceeds(bobDb.doc("produtos/prod_global_1").get());
  await assertSucceeds(bobDb.collection("produtos").get());

  // Bob can edit sku/nomeItem/atualizadoEm without altering creator fields
  await assertSucceeds(
    bobDb.doc("produtos/prod_global_1").update({
      nomeItem: "Produto Global A Revisado",
      atualizadoEm: new Date(),
    })
  );

  // Bob cannot overwrite creator metadata or add ghost fields
  await assertFails(
    bobDb.doc("produtos/prod_global_1").update({
      nomeItem: "Spoof",
      criadoPorEmail: "bob@test.com",
      atualizadoEm: new Date(),
    })
  );
  await assertFails(
    bobDb.doc("produtos/prod_global_1").update({
      userId: BOB_UID,
      atualizadoEm: new Date(),
    })
  );
  await assertFails(
    bobDb.doc("produtos/prod_global_1").update({
      nomeItem: "Produto Hack",
      atualizadoEm: new Date(),
      ghost: true,
    })
  );

  // Regular user Bob cannot physically delete global product (DEV only)
  await assertFails(bobDb.doc("produtos/prod_global_1").delete());

  // Bob can soft-delete the global product
  await assertSucceeds(
    bobDb.doc("produtos/prod_global_1").update({
      excluido: true,
      excluidoEm: new Date(Date.now() - 1000),
      excluidoPorUid: BOB_UID,
      excluidoPorNome: "Bob",
      excluidoPorEmail: "bob@test.com",
      atualizadoEm: new Date(Date.now() - 1000),
    })
  );
});

test("Legacy per-user /users/{userId}/produtos remains owner-only for migration", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const legacyRef = aliceDb.doc(`users/${ALICE_UID}/produtos/prod_legacy`);

  await assertSucceeds(
    legacyRef.set({
      userId: ALICE_UID,
      sku: "LEG-1",
      nomeItem: "Item Legado",
      criadoEm: new Date(),
      atualizadoEm: new Date(),
    })
  );

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.doc(`users/${ALICE_UID}/produtos/prod_legacy`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/produtos`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/produtos/prod_legacy`).delete());

  await assertSucceeds(legacyRef.delete());
});

test("Owner can update movimentacao fields without changing immutable fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/registros_diarios/reg_upd`).set({
      userId: ALICE_UID,
      dataReferencia: "2026-11-15",
      turno: "1º Turno",
      setor: "Despaletização",
      criadoEm: new Date(),
      atualizadoEm: new Date(),
    })
  );

  const movRef = aliceDb.doc(`users/${ALICE_UID}/registros_diarios/reg_upd/movimentacoes/mov_1`);
  await assertSucceeds(
    movRef.set({
      userId: ALICE_UID,
      registroDiarioId: "reg_upd",
      tipo: "SAIDA",
      sku: "12345",
      descricao: "Produto A",
      lote: "LO6-311",
      quantidade: 4500,
      numeroPaletes: 1,
      produtoId: "prod_1",
      lancadoEm: new Date(),
    })
  );

  await assertSucceeds(
    movRef.update({
      quantidade: 5000,
      numeroPaletes: 2,
    })
  );

  // Changing tipo on update must fail
  await assertFails(
    movRef.update({
      tipo: "RETORNO",
    })
  );
});

const ADMIN_UID = "admin_henry";
const ADMIN_EMAIL = "henrysilva1707@gmail.com";

test("Verified admin (henrysilva1707@gmail.com) can query collectionGroup registros_diarios and read/edit/delete records from any account", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const bypassDb = context.firestore();
    await bypassDb.doc(`users/${ALICE_UID}/registros_diarios/reg_alice_1`).set({
      userId: ALICE_UID,
      dataReferencia: "2026-11-20",
      turno: "1º Turno",
      setor: "Cozinha",
      criadoPorNome: "Alice",
      criadoPorEmail: "alice@test.com",
      criadoEm: new Date(),
      atualizadoEm: new Date(),
    });
    await bypassDb.doc(`users/${ALICE_UID}/registros_diarios/reg_alice_1/movimentacoes/mov_alice_1`).set({
      userId: ALICE_UID,
      registroDiarioId: "reg_alice_1",
      tipo: "SAIDA",
      sku: "1001",
      descricao: "Óleo de Soja",
      lote: "L10",
      quantidade: 100,
      numeroPaletes: 1,
      lancadoEm: new Date(),
    });
    await bypassDb.doc(`users/${BOB_UID}/registros_diarios/reg_bob_1`).set({
      userId: BOB_UID,
      dataReferencia: "2026-11-21",
      turno: "2º Turno",
      setor: "Despaletização",
      criadoPorNome: "Bob",
      criadoPorEmail: "bob@test.com",
      criadoEm: new Date(),
      atualizadoEm: new Date(),
    });
    await bypassDb.doc(`users/${ALICE_UID}/setores/setor_alice`).set({
      userId: ALICE_UID,
      nome: "Câmara Fria",
      criadoEm: new Date(),
    });
  });

  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();

  // Admin can list all records across accounts via collectionGroup
  const groupSnap = await assertSucceeds(adminDb.collectionGroup("registros_diarios").get());
  if (groupSnap.size < 2) {
    throw new Error(`Expected >= 2 records in collectionGroup, got ${groupSnap.size}`);
  }

  // Admin can read & edit Alice's RegistroDiario
  const aliceRegRef = adminDb.doc(`users/${ALICE_UID}/registros_diarios/reg_alice_1`);
  await assertSucceeds(aliceRegRef.get());
  await assertSucceeds(
    aliceRegRef.update({
      turno: "2º Turno",
      setor: "Encaixotamento",
      atualizadoEm: new Date(),
    })
  );

  // Admin can read, add, edit, and delete Movimentacao inside Alice's record
  const aliceMovRef = adminDb.doc(`users/${ALICE_UID}/registros_diarios/reg_alice_1/movimentacoes/mov_alice_1`);
  await assertSucceeds(aliceMovRef.get());
  await assertSucceeds(
    aliceMovRef.update({
      quantidade: 250,
    })
  );
  await assertSucceeds(
    adminDb.doc(`users/${ALICE_UID}/registros_diarios/reg_alice_1/movimentacoes/mov_admin_add`).set({
      userId: ALICE_UID,
      registroDiarioId: "reg_alice_1",
      tipo: "RETORNO",
      sku: "1001",
      descricao: "Óleo de Soja",
      lote: "L10",
      quantidade: 20,
      numeroPaletes: 1,
      lancadoEm: new Date(),
    })
  );
  await assertSucceeds(aliceMovRef.delete());

  // Admin can delete Alice's sector and record
  await assertSucceeds(adminDb.doc(`users/${ALICE_UID}/setores/setor_alice`).delete());
  await assertSucceeds(aliceRegRef.delete());
});

test("Unverified email spoofing admin email and regular users are denied collectionGroup and cross-user admin privileges", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const bypassDb = context.firestore();
    await bypassDb.doc(`users/${ALICE_UID}/registros_diarios/reg_protected`).set({
      userId: ALICE_UID,
      dataReferencia: "2026-11-20",
      turno: "1º Turno",
      setor: "Cozinha",
      criadoEm: new Date(),
      atualizadoEm: new Date(),
    });
  });

  // Spoofed unverified token claiming admin email must fail
  const spoofedDb = testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  await assertFails(spoofedDb.collectionGroup("registros_diarios").get());
  await assertFails(spoofedDb.doc(`users/${ALICE_UID}/registros_diarios/reg_protected`).get());
  await assertFails(spoofedDb.doc(`users/${ALICE_UID}/registros_diarios/reg_protected`).delete());

  // Regular verified user Bob must also fail collectionGroup and cross-user access
  const bobVerifiedDb = testEnv.authenticatedContext(BOB_UID, {
    email: "bob@test.com",
    email_verified: true,
  }).firestore();
  await assertFails(bobVerifiedDb.collectionGroup("registros_diarios").get());
  await assertFails(bobVerifiedDb.doc(`users/${ALICE_UID}/registros_diarios/reg_protected`).get());
});

test("Connected accounts /contas_conectadas/{userId}: owner creates USUARIO/DEV only, DEV assigns ADMIN/USUARIO, DEV/ADMIN can list", async () => {
  await testEnv.clearFirestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertFails(unauthDb.collection("contas_conectadas").get());
  await assertFails(
    unauthDb.doc(`contas_conectadas/${ALICE_UID}`).set({
      userId: ALICE_UID,
      nome: "Alice",
      email: "alice@test.com",
      cargo: "USUARIO",
      statusAcesso: "PENDENTE",
      solicitadoEm: new Date(Date.now() - 1000),
      ultimoAcessoEm: new Date(Date.now() - 1000),
    })
  );

  // Regular user cannot self-assign ADMIN or DEV on create
  await assertFails(
    aliceDb.doc(`contas_conectadas/${ALICE_UID}`).set({
      userId: ALICE_UID,
      nome: "Alice",
      email: "alice@test.com",
      cargo: "ADMIN",
      statusAcesso: "PENDENTE",
      solicitadoEm: new Date(Date.now() - 1000),
      ultimoAcessoEm: new Date(Date.now() - 1000),
    })
  );

  // Regular user cannot self-authorize on create
  await assertFails(
    aliceDb.doc(`contas_conectadas/${ALICE_UID}`).set({
      userId: ALICE_UID,
      nome: "Alice",
      email: "alice@test.com",
      cargo: "USUARIO",
      statusAcesso: "AUTORIZADO",
      ultimoAcessoEm: new Date(Date.now() - 1000),
    })
  );

  // Alice creates her own doc as USUARIO with statusAcesso PENDENTE
  await assertSucceeds(
    aliceDb.doc(`contas_conectadas/${ALICE_UID}`).set({
      userId: ALICE_UID,
      nome: "Alice",
      email: "alice@test.com",
      cargo: "USUARIO",
      statusAcesso: "PENDENTE",
      solicitadoEm: new Date(Date.now() - 1000),
      ultimoAcessoEm: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(aliceDb.doc(`contas_conectadas/${ALICE_UID}`).get());

  // Alice cannot escalate her own cargo to ADMIN or self-authorize
  await assertFails(
    aliceDb.doc(`contas_conectadas/${ALICE_UID}`).update({
      cargo: "ADMIN",
    })
  );
  await assertFails(
    aliceDb.doc(`contas_conectadas/${ALICE_UID}`).update({
      statusAcesso: "AUTORIZADO",
    })
  );

  // Bob creates his own doc as PENDENTE, cannot read Alice's or list collection
  await assertSucceeds(
    bobDb.doc(`contas_conectadas/${BOB_UID}`).set({
      userId: BOB_UID,
      nome: "Bob",
      email: "bob@test.com",
      cargo: "USUARIO",
      statusAcesso: "PENDENTE",
      solicitadoEm: new Date(Date.now() - 1000),
      ultimoAcessoEm: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(bobDb.doc(`contas_conectadas/${BOB_UID}`).get());
  await assertFails(bobDb.doc(`contas_conectadas/${ALICE_UID}`).get());
  await assertFails(bobDb.collection("contas_conectadas").get());
  await assertFails(
    bobDb.doc(`contas_conectadas/${ALICE_UID}`).set({
      userId: BOB_UID,
      nome: "Spoof",
      email: "bob@test.com",
      cargo: "USUARIO",
      statusAcesso: "PENDENTE",
      solicitadoEm: new Date(Date.now() - 1000),
      ultimoAcessoEm: new Date(Date.now() - 1000),
    })
  );

  // Spoofed unverified DEV email cannot list, change cargo, or delete
  const spoofedDb = testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  await assertFails(spoofedDb.collection("contas_conectadas").get());
  await assertFails(spoofedDb.doc(`contas_conectadas/${ALICE_UID}`).update({ cargo: "ADMIN" }));
  await assertFails(spoofedDb.doc(`contas_conectadas/${ALICE_UID}`).delete());

  // Verified DEV creates own doc with cargo DEV and assigns ADMIN to Alice
  const devDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  await assertSucceeds(
    devDb.doc(`contas_conectadas/${ADMIN_UID}`).set({
      userId: ADMIN_UID,
      nome: "Henry",
      email: ADMIN_EMAIL,
      cargo: "DEV",
      ultimoAcessoEm: new Date(),
    })
  );
  const snap = await assertSucceeds(devDb.collection("contas_conectadas").get());
  if (snap.size !== 3) {
    throw new Error(`Expected 3 connected accounts, got ${snap.size}`);
  }

  // DEV assigns ADMIN to Alice and reverts back to USUARIO; assigning DEV to others fails
  await assertSucceeds(devDb.doc(`contas_conectadas/${ALICE_UID}`).update({ cargo: "ADMIN" }));
  await assertFails(devDb.doc(`contas_conectadas/${ALICE_UID}`).update({ cargo: "DEV" }));
  await assertSucceeds(devDb.doc(`contas_conectadas/${ALICE_UID}`).update({ cargo: "USUARIO" }));

  // DEV can create a missing connected account doc when assigning ADMIN/USUARIO
  const missingUid = "legacy_user_999";
  await assertSucceeds(
    devDb.doc(`contas_conectadas/${missingUid}`).set({
      userId: missingUid,
      nome: "Legacy User",
      email: "legacy@test.com",
      cargo: "ADMIN",
      ultimoAcessoEm: new Date(Date.now() - 1000),
    })
  );
  // DEV still cannot create another user's doc with DEV role or spoofed DEV email
  await assertFails(
    devDb.doc("contas_conectadas/legacy_dev_fail").set({
      userId: "legacy_dev_fail",
      nome: "Fake Dev",
      email: "fake@test.com",
      cargo: "DEV",
      ultimoAcessoEm: new Date(Date.now() - 1000),
    })
  );

  // DEV can repair a legacy incomplete connected account doc while assigning ADMIN
  const partialLegacyUid = "partial_legacy_777";
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().doc(`contas_conectadas/${partialLegacyUid}`).set({
      nome: "Partial Legacy",
      email: "partial@test.com",
      cargo: "USUARIO",
    });
  });
  await assertSucceeds(
    devDb.doc(`contas_conectadas/${partialLegacyUid}`).update({
      userId: partialLegacyUid,
      nome: "Partial Legacy",
      email: "partial@test.com",
      cargo: "ADMIN",
      ultimoAcessoEm: new Date(Date.now() - 1000),
    })
  );

  // Regular user cannot create doc for another user
  await assertFails(
    aliceDb.doc("contas_conectadas/another_user_uid").set({
      userId: "another_user_uid",
      nome: "Another",
      email: "another@test.com",
      cargo: "ADMIN",
      ultimoAcessoEm: new Date(Date.now() - 1000),
    })
  );

  // DEV can delete a non-DEV account doc
  await assertSucceeds(devDb.doc(`contas_conectadas/${BOB_UID}`).delete());
});

test("Promoted ADMIN can read/edit/delete other accounts' records & movements, but cannot change role tags or app update config", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const bypassDb = context.firestore();
    await bypassDb.doc(`contas_conectadas/${ALICE_UID}`).set({
      userId: ALICE_UID,
      nome: "Alice Admin",
      email: "alice@test.com",
      cargo: "ADMIN",
      ultimoAcessoEm: new Date(),
    });
    await bypassDb.doc(`contas_conectadas/${BOB_UID}`).set({
      userId: BOB_UID,
      nome: "Bob User",
      email: "bob@test.com",
      cargo: "USUARIO",
      ultimoAcessoEm: new Date(),
    });
    await bypassDb.doc(`users/${BOB_UID}/registros_diarios/reg_bob_admin_test`).set({
      userId: BOB_UID,
      dataReferencia: "2026-12-10",
      turno: "1º Turno",
      setor: "Cozinha",
      criadoPorNome: "Bob User",
      criadoPorEmail: "bob@test.com",
      criadoEm: new Date(),
      atualizadoEm: new Date(),
    });
    await bypassDb.doc(`users/${BOB_UID}/registros_diarios/reg_bob_admin_test/movimentacoes/mov_bob_1`).set({
      userId: BOB_UID,
      registroDiarioId: "reg_bob_admin_test",
      tipo: "SAIDA",
      sku: "12345",
      descricao: "Óleo",
      lote: "L1",
      quantidade: 100,
      numeroPaletes: 1,
      lancadoEm: new Date(),
    });
  });

  const aliceAdminDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@test.com",
    email_verified: true,
  }).firestore();

  // Promoted ADMIN can list accounts and query collectionGroup registros_diarios
  await assertSucceeds(aliceAdminDb.collection("contas_conectadas").get());
  const groupSnap = await assertSucceeds(aliceAdminDb.collectionGroup("registros_diarios").get());
  if (groupSnap.size < 1) {
    throw new Error("Expected ADMIN to read collectionGroup registros_diarios");
  }

  // Promoted ADMIN can edit Bob's record and movement, and cannot physically delete (DEV only)
  const bobRegRef = aliceAdminDb.doc(`users/${BOB_UID}/registros_diarios/reg_bob_admin_test`);
  const bobMovRef = aliceAdminDb.doc(`users/${BOB_UID}/registros_diarios/reg_bob_admin_test/movimentacoes/mov_bob_1`);
  await assertSucceeds(bobRegRef.update({ setor: "Encaixotamento", atualizadoEm: new Date(Date.now() - 1000) }));
  await assertSucceeds(bobMovRef.update({ quantidade: 220 }));
  await assertFails(bobMovRef.delete());
  await assertFails(bobRegRef.delete());
  await assertSucceeds(bobMovRef.update({ excluido: true, excluidoEm: new Date(Date.now() - 1000) }));
  await assertSucceeds(bobRegRef.update({ excluido: true, excluidoEm: new Date(Date.now() - 1000), atualizadoEm: new Date(Date.now() - 1000) }));

  // Promoted ADMIN CANNOT modify role tags, delete connected accounts, or write app update config
  await assertFails(aliceAdminDb.doc(`contas_conectadas/${BOB_UID}`).update({ cargo: "ADMIN" }));
  await assertFails(aliceAdminDb.doc(`contas_conectadas/${BOB_UID}`).delete());
  await assertFails(
    aliceAdminDb.doc("configuracoes/atualizacoes").set({
      githubRepo: "alice/hacked",
      atualizadoPorEmail: "alice@test.com",
      atualizadoEm: new Date(),
    })
  );
});

test("Global /setores/{setorId} and /categorias/{categoriaId}: any signed-in user can read; only DEV and ADMIN can add, edit, and delete", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceUserDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const devDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();

  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().doc(`contas_conectadas/${BOB_UID}`).set({
      userId: BOB_UID,
      nome: "Bob Admin",
      email: "bob@test.com",
      cargo: "ADMIN",
      ultimoAcessoEm: new Date(),
    });
  });

  await assertFails(unauthDb.collection("setores").get());
  await assertFails(unauthDb.collection("categorias").get());

  // Regular USUARIO cannot create/update/delete sectors or categories
  await assertFails(
    aliceUserDb.doc("setores/padrao_cozinha").set({
      userId: ALICE_UID,
      nome: "Cozinha",
      categoriasPermitidas: ["cat_insumos"],
      criadoEm: new Date(),
      atualizadoEm: new Date(),
    })
  );
  await assertFails(
    aliceUserDb.doc("categorias/cat_caixas").set({
      userId: ALICE_UID,
      nome: "Caixas",
      contaEstoqueCaixas: true,
      criadoEm: new Date(),
      atualizadoEm: new Date(),
    })
  );
  await assertFails(
    aliceUserDb.doc("configuracoes/setores_seed").set({
      initialized: true,
      atualizadoEm: new Date(),
    })
  );

  // ADMIN and DEV can create, update, seed, and delete sectors and categories
  await assertSucceeds(
    adminDb.doc("setores/padrao_cozinha").set({
      userId: BOB_UID,
      nome: "Cozinha",
      categoriasPermitidas: ["cat_insumos"],
      criadoEm: new Date(),
      atualizadoEm: new Date(),
    })
  );
  await assertSucceeds(
    devDb.doc("categorias/cat_caixas").set({
      userId: ADMIN_UID,
      nome: "Caixas",
      contaEstoqueCaixas: true,
      criadoEm: new Date(),
      atualizadoEm: new Date(),
    })
  );
  await assertSucceeds(
    devDb.doc("configuracoes/setores_seed").set({
      initialized: true,
      atualizadoEm: new Date(),
    })
  );
  await assertSucceeds(
    adminDb.doc("configuracoes/categorias_seed").set({
      initialized: true,
      atualizadoEm: new Date(),
    })
  );

  // Regular USUARIO CAN read/list both collections
  await assertSucceeds(aliceUserDb.collection("setores").get());
  await assertSucceeds(aliceUserDb.collection("categorias").get());

  // Regular USUARIO CANNOT edit or delete sectors/categories
  await assertFails(
    aliceUserDb.doc("setores/padrao_cozinha").update({
      nome: "Hacked",
      atualizadoEm: new Date(),
    })
  );
  await assertFails(aliceUserDb.doc("setores/padrao_cozinha").delete());
  await assertFails(
    aliceUserDb.doc("categorias/cat_caixas").update({
      nome: "Hacked",
      atualizadoEm: new Date(),
    })
  );
  await assertFails(aliceUserDb.doc("categorias/cat_caixas").delete());

  // ADMIN/DEV can edit categoriasPermitidas and delete
  await assertSucceeds(
    devDb.doc("setores/padrao_cozinha").update({
      nome: "Cozinha Industrial",
      categoriasPermitidas: ["cat_insumos", "cat_outros"],
      atualizadoEm: new Date(),
    })
  );
  await assertSucceeds(
    adminDb.doc("categorias/cat_caixas").update({
      nome: "Caixas Papelão",
      contaEstoqueCaixas: true,
      atualizadoEm: new Date(),
    })
  );
  // Cannot alter userId on update
  await assertFails(
    devDb.doc("setores/padrao_cozinha").update({
      userId: ADMIN_UID,
      nome: "Spoof",
      atualizadoEm: new Date(),
    })
  );
  // ADMIN cannot physically delete setor (DEV only), can soft-delete
  await assertFails(adminDb.doc("setores/padrao_cozinha").delete());
  await assertSucceeds(adminDb.doc("setores/padrao_cozinha").update({ excluido: true, atualizadoEm: new Date(Date.now() - 1000) }));
  await assertSucceeds(devDb.doc("setores/padrao_cozinha").delete());
  await assertSucceeds(devDb.doc("categorias/cat_caixas").delete());
});

test("Global /produtos/{produtoId} category configuration: only DEV and ADMIN can assign or modify category", async () => {
  const aliceUserDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().doc(`contas_conectadas/${BOB_UID}`).set({
      userId: BOB_UID,
      nome: "Bob Admin",
      email: "bob@test.com",
      cargo: "ADMIN",
      ultimoAcessoEm: new Date(),
    });
  });

  // Regular USUARIO cannot create product with category configured
  await assertFails(
    aliceUserDb.doc("produtos/sku_2600040_caixa").set({
      userId: ALICE_UID,
      sku: "2600040",
      nomeItem: "Caixa Sardinha 170g",
      categoriaId: "cat_caixas",
      categoriaNome: "Caixas",
      criadoEm: new Date(),
      atualizadoEm: new Date(),
    })
  );

  // Regular USUARIO CAN create product without category
  await assertSucceeds(
    aliceUserDb.doc("produtos/sku_2600040_caixa").set({
      userId: ALICE_UID,
      sku: "2600040",
      nomeItem: "Caixa Sardinha 170g",
      criadoEm: new Date(),
      atualizadoEm: new Date(),
    })
  );

  // Regular USUARIO cannot attach category on update
  await assertFails(
    aliceUserDb.doc("produtos/sku_2600040_caixa").update({
      categoriaId: "cat_caixas",
      categoriaNome: "Caixas",
      atualizadoEm: new Date(),
    })
  );

  // ADMIN CAN configure category on update and regular USUARIO can still edit SKU/nome without altering category
  await assertSucceeds(
    adminDb.doc("produtos/sku_2600040_caixa").update({
      categoriaId: "cat_caixas",
      categoriaNome: "Caixas",
      atualizadoEm: new Date(),
    })
  );
  await assertSucceeds(
    aliceUserDb.doc("produtos/sku_2600040_caixa").update({
      nomeItem: "Caixa Sardinha 170g Atualizada",
      atualizadoEm: new Date(),
    })
  );
  // Regular USUARIO cannot clear/change existing category
  await assertFails(
    aliceUserDb.doc("produtos/sku_2600040_caixa").update({
      categoriaId: "cat_latas",
      categoriaNome: "Latas",
      atualizadoEm: new Date(),
    })
  );
});

test("App update config /configuracoes/atualizacoes: signed-in users can read, only verified admin can write valid slug", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const spoofedDb = testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();

  const docPath = "configuracoes/atualizacoes";

  await assertFails(unauthDb.doc(docPath).get());
  await assertFails(
    aliceDb.doc(docPath).set({
      githubRepo: "alice/app",
      atualizadoPorEmail: "alice@test.com",
      atualizadoEm: new Date(),
    })
  );
  await assertFails(
    spoofedDb.doc(docPath).set({
      githubRepo: "spoof/app",
      atualizadoPorEmail: ADMIN_EMAIL,
      atualizadoEm: new Date(),
    })
  );

  // Invalid githubRepo format must fail even for admin
  await assertFails(
    adminDb.doc(docPath).set({
      githubRepo: "not a valid repo",
      atualizadoPorEmail: ADMIN_EMAIL,
      atualizadoEm: new Date(),
    })
  );

  // Verified admin writes valid slug
  await assertSucceeds(
    adminDb.doc(docPath).set({
      githubRepo: "henrysilva1707/crusoe-foods",
      atualizadoPorEmail: ADMIN_EMAIL,
      atualizadoEm: new Date(),
    })
  );

  // Regular signed-in user Alice can read config doc, cannot list configuracoes or delete it
  await assertSucceeds(aliceDb.doc(docPath).get());
  await assertFails(aliceDb.collection("configuracoes").get());
  await assertFails(aliceDb.doc(docPath).delete());
});

test("Movimentacao accepts and validates extended pallet sheet metadata fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/registros_diarios/reg_pallet`).set({
      userId: ALICE_UID,
      dataReferencia: "2026-12-09",
      turno: "1º Turno",
      setor: "Despaletização",
      criadoEm: new Date(),
      atualizadoEm: new Date(),
    })
  );

  const movRef = aliceDb.doc(`users/${ALICE_UID}/registros_diarios/reg_pallet/movimentacoes/mov_pallet_1`);
  await assertSucceeds(
    movRef.set({
      userId: ALICE_UID,
      registroDiarioId: "reg_pallet",
      tipo: "SAIDA",
      sku: "2600040",
      descricao: "CP RO-170 AT SOLIDO OLEO",
      lote: "LO6-272",
      quantidade: 6300,
      numeroPaletes: 1,
      materiaPrima: "LI607221",
      numeroPrensa: "01",
      numeroOrdem: "18",
      dataFabricacao: "29.09.2026",
      horaCriacao: "18:38:10",
      paleteMp: "2603380-2642546-003",
      sscc: "378989431633758378",
      codigoBarras: "(00)378989431633758378",
      lancadoEm: new Date(),
    })
  );

  await assertSucceeds(
    movRef.update({
      numeroOrdem: "19",
      paleteMp: "2603380-2642546-004",
    })
  );

  // Exceeding field length limits must fail
  await assertFails(
    movRef.update({
      numeroPrensa: "X".repeat(33),
    })
  );
  await assertFails(
    movRef.update({
      codigoBarras: "9".repeat(97),
    })
  );

  // Stock deduction & return audit metadata must be accepted within limits and reject invalid bounds
  await assertSucceeds(
    movRef.update({
      estoqueBaixadoQtd: 6300,
      estoqueRuaId: "rua_01",
      estoqueRetornadoQtd: 0,
      estoqueRetornoCaixaId: "caixa_ret_01",
    })
  );
  await assertFails(
    movRef.update({
      estoqueBaixadoQtd: -5,
    })
  );
  await assertFails(
    movRef.update({
      estoqueRetornadoQtd: -1,
    })
  );
});

test("Global /ruas and /ruas/{ruaId}/caixas: authenticated sharing, parent check, validation, and immutability", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  // Unauthenticated access denied
  await assertFails(unauthDb.collection("ruas").get());
  await assertFails(
    unauthDb.doc("ruas/rua_01").set({
      userId: ALICE_UID,
      nome: "Rua 01",
      criadoEm: new Date(),
      atualizadoEm: new Date(),
    })
  );

  // Rejects shadow field and userId spoofing on create
  await assertFails(
    aliceDb.doc("ruas/rua_spoof").set({
      userId: BOB_UID,
      nome: "Rua Spoof",
      criadoEm: new Date(),
      atualizadoEm: new Date(),
    })
  );
  await assertFails(
    aliceDb.doc("ruas/rua_shadow").set({
      userId: ALICE_UID,
      nome: "Rua Shadow",
      criadoEm: new Date(),
      atualizadoEm: new Date(),
      extraField: true,
    })
  );

  // Alice creates Rua 01
  const ruaRefAlice = aliceDb.doc("ruas/rua_01");
  await assertSucceeds(
    ruaRefAlice.set({
      userId: ALICE_UID,
      nome: "Rua 01",
      observacao: "Corredor principal",
      criadoPorNome: "Alice",
      criadoPorEmail: "alice@test.com",
      criadoEm: new Date(),
      atualizadoEm: new Date(),
    })
  );

  // Bob can read, list, and edit Rua 01 nome/observacao, but cannot alter userId or criadoPorEmail
  await assertSucceeds(bobDb.collection("ruas").get());
  await assertSucceeds(
    bobDb.doc("ruas/rua_01").update({
      nome: "Rua 01 - Lado A",
      observacao: "Atualizado pelo turno",
      atualizadoEm: new Date(),
    })
  );
  await assertFails(
    bobDb.doc("ruas/rua_01").update({
      userId: BOB_UID,
      atualizadoEm: new Date(),
    })
  );
  await assertFails(
    bobDb.doc("ruas/rua_01").update({
      criadoPorEmail: "bob@test.com",
      atualizadoEm: new Date(),
    })
  );

  // Orphan caixa without existing parent rua must fail
  await assertFails(
    aliceDb.doc("ruas/rua_inexistente/caixas/caixa_orphan").set({
      userId: ALICE_UID,
      ruaId: "rua_inexistente",
      sku: "2600040",
      descricao: "Caixa Papelão 170g",
      lote: "L01",
      quantidade: 1200,
      numeroPaletes: 1,
      lancadoEm: new Date(),
      atualizadoEm: new Date(),
    })
  );

  // Alice creates CaixaEstoque inside rua_01 (1 pallet)
  const caixaRefAlice = aliceDb.doc("ruas/rua_01/caixas/caixa_1");
  await assertSucceeds(
    caixaRefAlice.set({
      userId: ALICE_UID,
      ruaId: "rua_01",
      sku: "2600040",
      descricao: "Caixa Papelão 170g",
      lote: "L01",
      quantidade: 1200,
      numeroPaletes: 1,
      produtoId: "prod_2600040",
      observacao: "Entrada turno 1",
      lancadoEm: new Date(),
      atualizadoEm: new Date(),
    })
  );

  // Reject invalid quantidade <= 0 or mismatched ruaId
  await assertFails(
    aliceDb.doc("ruas/rua_01/caixas/caixa_bad_qty").set({
      userId: ALICE_UID,
      ruaId: "rua_01",
      sku: "2600040",
      descricao: "Caixa Papelão 170g",
      lote: "",
      quantidade: 0,
      numeroPaletes: 1,
      lancadoEm: new Date(),
      atualizadoEm: new Date(),
    })
  );
  await assertFails(
    aliceDb.doc("ruas/rua_01/caixas/caixa_bad_rua").set({
      userId: ALICE_UID,
      ruaId: "outra_rua",
      sku: "2600040",
      descricao: "Caixa Papelão 170g",
      lote: "",
      quantidade: 100,
      numeroPaletes: 1,
      lancadoEm: new Date(),
      atualizadoEm: new Date(),
    })
  );

  // Bob can list caixas and deduct partial quantity from Alice's caixa when registering SAIDA
  await assertSucceeds(bobDb.collection("ruas/rua_01/caixas").get());
  await assertSucceeds(
    bobDb.doc("ruas/rua_01/caixas/caixa_1").update({
      quantidade: 800,
      atualizadoEm: new Date(),
    })
  );

  // Cannot mutate ruaId or userId on update
  await assertFails(
    bobDb.doc("ruas/rua_01/caixas/caixa_1").update({
      ruaId: "rua_02",
      atualizadoEm: new Date(),
    })
  );
  await assertFails(
    bobDb.doc("ruas/rua_01/caixas/caixa_1").update({
      userId: BOB_UID,
      atualizadoEm: new Date(),
    })
  );

  // Cannot create caixa with status != ATIVO
  await assertFails(
    aliceDb.doc("ruas/rua_01/caixas/caixa_bad_status").set({
      userId: ALICE_UID,
      ruaId: "rua_01",
      sku: "2600040",
      descricao: "Caixa Papelão 170g",
      lote: "L01",
      quantidade: 100,
      numeroPaletes: 1,
      status: "ESGOTADO",
      lancadoEm: new Date(),
      atualizadoEm: new Date(),
    })
  );

  // Bob can mark depleted caixa as ESGOTADO with quantidade = 0 (no physical delete)
  await assertSucceeds(
    bobDb.doc("ruas/rua_01/caixas/caixa_1").update({
      quantidade: 0,
      status: "ESGOTADO",
      encerradoEm: new Date(Date.now() - 1000),
      encerradoPorUid: BOB_UID,
      encerradoPorNome: "Bob",
      encerradoPorEmail: "bob@test.com",
      atualizadoEm: new Date(Date.now() - 1000),
    })
  );

  // Regular user Bob CANNOT physically delete caixa or rua
  await assertFails(bobDb.doc("ruas/rua_01/caixas/caixa_1").delete());
  await assertFails(bobDb.doc("ruas/rua_01").delete());

  // Verified DEV can physically delete if ever needed
  const devDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  await assertSucceeds(devDb.doc("ruas/rua_01/caixas/caixa_1").delete());
  await assertSucceeds(devDb.doc("ruas/rua_01").delete());
});

test("auditoria_servidor is strictly read-only for DEV and denies all client writes", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const bypassDb = context.firestore();
    await bypassDb.doc("auditoria_servidor/evt_server_1").set({
      origem: "SERVIDOR_CLOUD_FUNCTION",
      evento: "ESGOTADO",
      entidade: "CAIXA",
      docId: "caixa_1",
      docPath: "ruas/rua_01/caixas/caixa_1",
      titulo: "2600040 • Caixa Papelão",
      resumo: "Palete encerrado como ESGOTADO",
      criadoEm: new Date(Date.now() - 1000),
    });
  });

  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const devDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();

  // Unauthenticated and regular users cannot read or write
  await assertFails(unauthDb.doc("auditoria_servidor/evt_server_1").get());
  await assertFails(aliceDb.doc("auditoria_servidor/evt_server_1").get());
  await assertFails(aliceDb.collection("auditoria_servidor").get());
  await assertFails(aliceDb.doc("auditoria_servidor/evt_forged").set({ evento: "FORGED" }));

  // DEV can read server audit trail, but even DEV CANNOT create, modify, or delete it from the app
  await assertSucceeds(devDb.doc("auditoria_servidor/evt_server_1").get());
  await assertSucceeds(devDb.collection("auditoria_servidor").get());
  await assertFails(devDb.doc("auditoria_servidor/evt_dev_forged").set({ evento: "FORGED" }));
  await assertFails(devDb.doc("auditoria_servidor/evt_server_1").update({ resumo: "Tampered" }));
  await assertFails(devDb.doc("auditoria_servidor/evt_server_1").delete());
});

test("New account authorization & revocation gate: PENDENTE, RECUSADO retry loop, AUTORIZADO, REVOGADO, and legacy compatibility", async () => {
  await testEnv.clearFirestore();
  const NEW_UID = "new_user_001";
  const LEGACY_UID = "legacy_user_002";

  const newDb = testEnv.authenticatedContext(NEW_UID, {
    email: "novo@test.com",
    email_verified: true,
  }).firestore();
  const legacyDb = testEnv.authenticatedContext(LEGACY_UID, {
    email: "antigo@test.com",
    email_verified: true,
  }).firestore();
  const devDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();

  const pastNow = new Date(Date.now() - 1000);

  // Legacy account without statusAcesso field remains automatically AUTORIZADO
  await seedAccount(LEGACY_UID, {
    nome: "Conta Antiga",
    email: "antigo@test.com",
    omitStatusAcesso: true,
  });
  await assertSucceeds(legacyDb.collection("ruas").get());
  await assertSucceeds(legacyDb.collection("produtos").get());
  await assertSucceeds(
    legacyDb.doc(`users/${LEGACY_UID}/registros_diarios/reg_legacy`).set({
      userId: LEGACY_UID,
      dataReferencia: "2026-12-19",
      turno: "1º Turno",
      setor: "Cozinha",
      criadoEm: pastNow,
      atualizadoEm: pastNow,
    })
  );

  // Brand-new non-DEV user cannot self-create as AUTORIZADO or omit statusAcesso
  await assertFails(
    newDb.doc(`contas_conectadas/${NEW_UID}`).set({
      userId: NEW_UID,
      nome: "Novo Usuário",
      email: "novo@test.com",
      cargo: "USUARIO",
      statusAcesso: "AUTORIZADO",
      ultimoAcessoEm: pastNow,
    })
  );
  await assertFails(
    newDb.doc(`contas_conectadas/${NEW_UID}`).set({
      userId: NEW_UID,
      nome: "Novo Usuário",
      email: "novo@test.com",
      cargo: "USUARIO",
      ultimoAcessoEm: pastNow,
    })
  );

  // Brand-new non-DEV user creates account as PENDENTE
  const newAccRef = newDb.doc(`contas_conectadas/${NEW_UID}`);
  await assertSucceeds(
    newAccRef.set({
      userId: NEW_UID,
      nome: "Novo Usuário",
      email: "novo@test.com",
      cargo: "USUARIO",
      statusAcesso: "PENDENTE",
      solicitadoEm: pastNow,
      ultimoAcessoEm: pastNow,
    })
  );

  // PENDENTE user is blocked from operational collections and legacy paths
  await assertFails(newDb.collection("ruas").get());
  await assertFails(newDb.collection("produtos").get());
  await assertFails(newDb.collection(`users/${NEW_UID}/registros_diarios`).get());
  await assertFails(newDb.collection(`users/${NEW_UID}/produtos`).get());
  await assertFails(newDb.collection(`users/${NEW_UID}/setores`).get());
  await assertFails(
    newDb.doc("historico_auditoria/aud_pend").set({
      userId: NEW_UID,
      entidade: "CONTA",
      acao: "EDICAO",
      docId: NEW_UID,
      docPath: `contas_conectadas/${NEW_UID}`,
      titulo: "Test",
      resumo: "Test",
      criadoEm: pastNow,
    })
  );

  // DEV refuses request (PENDENTE -> RECUSADO)
  await assertSucceeds(
    devDb.doc(`contas_conectadas/${NEW_UID}`).update({
      statusAcesso: "RECUSADO",
      statusAtualizadoEm: pastNow,
      statusAtualizadoPorEmail: ADMIN_EMAIL,
    })
  );

  // RECUSADO user still blocked from operational collections and cannot jump to AUTORIZADO
  await assertFails(newDb.collection("ruas").get());
  await assertFails(newAccRef.update({ statusAcesso: "AUTORIZADO" }));

  // RECUSADO user can retry by switching back to PENDENTE
  await assertSucceeds(
    newAccRef.update({
      nome: "Novo Usuário",
      email: "novo@test.com",
      statusAcesso: "PENDENTE",
      solicitadoEm: pastNow,
      ultimoAcessoEm: pastNow,
    })
  );

  // DEV approves (PENDENTE -> AUTORIZADO) and logs CONTA audit event
  await assertSucceeds(
    devDb.doc(`contas_conectadas/${NEW_UID}`).update({
      statusAcesso: "AUTORIZADO",
      statusAtualizadoEm: pastNow,
      statusAtualizadoPorEmail: ADMIN_EMAIL,
    })
  );
  await assertSucceeds(
    devDb.doc("historico_auditoria/aud_aprov").set({
      userId: ADMIN_UID,
      entidade: "CONTA",
      acao: "EDICAO",
      docId: NEW_UID,
      docPath: `contas_conectadas/${NEW_UID}`,
      titulo: "Acesso autorizado",
      resumo: "novo@test.com aprovado",
      criadoEm: pastNow,
    })
  );

  // Now authorized user can access operational collections normally
  await assertSucceeds(newDb.collection("ruas").get());
  await assertSucceeds(newDb.collection("produtos").get());
  await assertSucceeds(
    newDb.doc(`users/${NEW_UID}/registros_diarios/reg_ok`).set({
      userId: NEW_UID,
      dataReferencia: "2026-12-19",
      turno: "1º Turno",
      setor: "Cozinha",
      criadoEm: pastNow,
      atualizadoEm: pastNow,
    })
  );

  // DEV revokes access (AUTORIZADO -> REVOGADO) without deleting account or records
  await assertSucceeds(
    devDb.doc(`contas_conectadas/${NEW_UID}`).update({
      statusAcesso: "REVOGADO",
      statusAtualizadoEm: pastNow,
      statusAtualizadoPorEmail: ADMIN_EMAIL,
    })
  );

  // REVOGADO user is immediately blocked from operational collections and CANNOT self-retry
  await assertFails(newDb.collection("ruas").get());
  await assertFails(newDb.collection("produtos").get());
  await assertFails(newDb.doc(`users/${NEW_UID}/registros_diarios/reg_ok`).get());
  await assertFails(
    newAccRef.update({
      statusAcesso: "PENDENTE",
      solicitadoEm: pastNow,
      ultimoAcessoEm: pastNow,
    })
  );
  await assertFails(newAccRef.update({ statusAcesso: "AUTORIZADO" }));

  // DEV restores access (REVOGADO -> AUTORIZADO) and historical record is intact
  await assertSucceeds(
    devDb.doc(`contas_conectadas/${NEW_UID}`).update({
      statusAcesso: "AUTORIZADO",
      statusAtualizadoEm: pastNow,
      statusAtualizadoPorEmail: ADMIN_EMAIL,
    })
  );
  await assertSucceeds(newDb.doc(`users/${NEW_UID}/registros_diarios/reg_ok`).get());
});

test("WMS /porta_paletes, /vagas and /movimentacoes_wms: structure permissions, slot operations, occupied delete protection, and immutable logs", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const devDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const pastNow = new Date(Date.now() - 1000);

  // Unauthenticated denied
  await assertFails(unauthDb.collection("porta_paletes").get());

  // Regular USUARIO cannot create porta_palete structure
  await assertFails(
    aliceDb.doc("porta_paletes/pp_02").set({
      userId: ALICE_UID,
      numero: 2,
      nome: "Corredor B",
      quantidadeColunas: 4,
      quantidadeNiveis: 3,
      vagasPorPosicao: 2,
      corMontantesHex: "#1E40AF",
      corLongarinasHex: "#F97316",
      vagasOcupadasCount: 0,
      vagasBloqueadasCount: 0,
      criadoEm: pastNow,
      atualizadoEm: pastNow,
    })
  );

  // DEV creates porta_palete structure and slots
  await assertSucceeds(
    devDb.doc("porta_paletes/pp_02").set({
      userId: ADMIN_UID,
      numero: 2,
      nome: "Corredor B — Motores e Elétrica",
      quantidadeColunas: 4,
      quantidadeNiveis: 3,
      vagasPorPosicao: 2,
      corMontantesHex: "#1E40AF",
      corLongarinasHex: "#F97316",
      vagasOcupadasCount: 0,
      vagasBloqueadasCount: 0,
      criadoEm: pastNow,
      atualizadoEm: pastNow,
    })
  );
  await assertSucceeds(
    devDb.doc("porta_paletes/pp_02/vagas/pos_01_1_a").set({
      userId: ADMIN_UID,
      portaPaleteId: "pp_02",
      numeroPP: 2,
      colunaY: 1,
      nivelZ: 1,
      vagaCodigo: "A",
      enderecoPosicao: "2-01-1",
      enderecoCompleto: "2-01-1-A",
      status: "LIVRE",
      produtoNome: "",
      sku: "",
      quantidade: 0,
      unidade: "UN",
      lote: "",
      atualizadoEm: pastNow,
    })
  );
  await assertSucceeds(
    devDb.doc("porta_paletes/pp_02/vagas/pos_04_3_b").set({
      userId: ADMIN_UID,
      portaPaleteId: "pp_02",
      numeroPP: 2,
      colunaY: 4,
      nivelZ: 3,
      vagaCodigo: "B",
      enderecoPosicao: "2-04-3",
      enderecoCompleto: "2-04-3-B",
      status: "LIVRE",
      produtoNome: "",
      sku: "",
      quantidade: 0,
      unidade: "UN",
      lote: "",
      atualizadoEm: pastNow,
    })
  );

  // Authorized USUARIO can read structures, list slots, and run collectionGroup search
  await assertSucceeds(aliceDb.collection("porta_paletes").get());
  await assertSucceeds(aliceDb.collectionGroup("vagas").get());

  // Authorized USUARIO can occupy a free slot and update parent counter ONLY
  await assertSucceeds(
    aliceDb.doc("porta_paletes/pp_02/vagas/pos_01_1_a").update({
      status: "OCUPADA",
      produtoNome: "Motor Elétrico 5CV",
      sku: "MOT-500",
      quantidade: 12,
      unidade: "UN",
      lote: "L2026-B",
      atualizadoEm: pastNow,
    })
  );
  await assertSucceeds(
    aliceDb.doc("porta_paletes/pp_02").update({
      vagasOcupadasCount: 1,
      atualizadoEm: pastNow,
    })
  );

  // Authorized USUARIO cannot resize structure or rename porta_palete
  await assertFails(
    aliceDb.doc("porta_paletes/pp_02").update({
      quantidadeColunas: 2,
      atualizadoEm: pastNow,
    })
  );

  // Even DEV cannot physically delete an OCUPADA slot directly via Firestore rules
  await assertFails(devDb.doc("porta_paletes/pp_02/vagas/pos_01_1_a").delete());

  // DEV can physically delete a LIVRE excess slot during safe structure shrink
  await assertSucceeds(devDb.doc("porta_paletes/pp_02/vagas/pos_04_3_b").delete());

  // Immutable WMS movement log
  await assertSucceeds(
    aliceDb.doc("movimentacoes_wms/mov_wms_1").set({
      userId: ALICE_UID,
      tipo: "ENTRADA",
      portaPaleteDestinoId: "pp_02",
      enderecoDestino: "2-01-1-A",
      sku: "MOT-500",
      produtoNome: "Motor Elétrico 5CV",
      quantidade: 12,
      unidade: "UN",
      lote: "L2026-B",
      criadoEm: pastNow,
    })
  );
  await assertFails(
    aliceDb.doc("movimentacoes_wms/mov_wms_1").update({ quantidade: 999 })
  );
  await assertFails(aliceDb.doc("movimentacoes_wms/mov_wms_1").delete());

  // INSUMOS module rack with same number X=2 does not conflict with ROTULOS pp_02
  await assertSucceeds(
    devDb.doc("porta_paletes/ins_pp_02").set({
      userId: ADMIN_UID,
      modulo: "INSUMOS",
      numero: 2,
      nome: "Corredor Insumos A",
      quantidadeColunas: 3,
      quantidadeNiveis: 2,
      vagasPorPosicao: 2,
      corMontantesHex: "#15803D",
      corLongarinasHex: "#22C55E",
      vagasOcupadasCount: 0,
      vagasBloqueadasCount: 0,
      criadoEm: pastNow,
      atualizadoEm: pastNow,
    })
  );

  // Invalid modulo value must fail
  await assertFails(
    devDb.doc("porta_paletes/bad_pp_01").set({
      userId: ADMIN_UID,
      modulo: "INVALIDO",
      numero: 9,
      nome: "Teste",
      quantidadeColunas: 1,
      quantidadeNiveis: 1,
      vagasPorPosicao: 1,
      criadoEm: pastNow,
      atualizadoEm: pastNow,
    })
  );

  // Soft-delete and DEV restore on porta_paletes
  await assertSucceeds(
    devDb.doc("porta_paletes/ins_pp_02").update({
      excluido: true,
      excluidoEm: pastNow,
      excluidoPorUid: ADMIN_UID,
      excluidoPorNome: "Dev",
      excluidoPorEmail: ADMIN_EMAIL,
      atualizadoEm: pastNow,
    })
  );
  await assertSucceeds(
    devDb.doc("porta_paletes/ins_pp_02").update({
      excluido: false,
      excluidoEm: null,
      excluidoPorUid: "",
      excluidoPorNome: "",
      excluidoPorEmail: "",
      atualizadoEm: pastNow,
    })
  );

  // INSUMOS movement log accepts modulo='INSUMOS' and rejects invalid modulo
  await assertSucceeds(
    aliceDb.doc("movimentacoes_wms/mov_ins_1").set({
      userId: ALICE_UID,
      modulo: "INSUMOS",
      tipo: "ENTRADA",
      portaPaleteDestinoId: "ins_pp_02",
      enderecoDestino: "2-01-1-A",
      sku: "INS-01",
      produtoNome: "Óleo de Soja",
      quantidade: 50,
      unidade: "L",
      lote: "INS26",
      criadoEm: pastNow,
    })
  );
  await assertFails(
    aliceDb.doc("movimentacoes_wms/mov_ins_bad").set({
      userId: ALICE_UID,
      modulo: "OUTRO",
      tipo: "ENTRADA",
      portaPaleteDestinoId: "ins_pp_02",
      enderecoDestino: "2-01-1-A",
      criadoEm: pastNow,
    })
  );
});

test("Expanded historico_auditoria accepts CRIACAO, DUPLICACAO, TRANSFERENCIA, MOVIMENTACAO, BLOQUEIO and WMS entities", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const devDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const pastNow = new Date(Date.now() - 1000);

  const validEntries = [
    { id: "aud_1", entidade: "PORTA_PALETE", acao: "CRIACAO" },
    { id: "aud_2", entidade: "PORTA_PALETE", acao: "DUPLICACAO" },
    { id: "aud_3", entidade: "VAGA_WMS", acao: "MOVIMENTACAO" },
    { id: "aud_4", entidade: "VAGA_WMS", acao: "TRANSFERENCIA" },
    { id: "aud_5", entidade: "VAGA_WMS", acao: "BLOQUEIO" },
    { id: "aud_6", entidade: "CAIXA", acao: "TRANSFERENCIA" },
    { id: "aud_7", entidade: "REGISTRO", acao: "CRIACAO" },
  ];

  for (const e of validEntries) {
    await assertSucceeds(
      aliceDb.doc(`historico_auditoria/${e.id}`).set({
        userId: ALICE_UID,
        entidade: e.entidade,
        acao: e.acao,
        docId: e.id,
        docPath: `porta_paletes/${e.id}`,
        titulo: `Evento ${e.id}`,
        resumo: `Resumo ${e.acao}`,
        criadoEm: pastNow,
      })
    );
  }

  // Regular user still cannot read or mutate historico_auditoria
  await assertFails(aliceDb.collection("historico_auditoria").get());
  await assertFails(aliceDb.doc("historico_auditoria/aud_1").update({ resumo: "Tampered" }));

  // DEV can read all entries
  await assertSucceeds(devDb.collection("historico_auditoria").get());

  // Unknown action or entity must fail
  await assertFails(
    aliceDb.doc("historico_auditoria/aud_invalid").set({
      userId: ALICE_UID,
      entidade: "INVALIDA",
      acao: "CRIACAO",
      docId: "x",
      docPath: "x/y",
      titulo: "Bad",
      resumo: "Bad",
      criadoEm: pastNow,
    })
  );
});



