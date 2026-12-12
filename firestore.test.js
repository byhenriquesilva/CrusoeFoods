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

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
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

  // Bob can delete the global product
  await assertSucceeds(bobDb.doc("produtos/prod_global_1").delete());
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
      ultimoAcessoEm: new Date(),
    })
  );

  // Regular user cannot self-assign ADMIN or DEV on create
  await assertFails(
    aliceDb.doc(`contas_conectadas/${ALICE_UID}`).set({
      userId: ALICE_UID,
      nome: "Alice",
      email: "alice@test.com",
      cargo: "ADMIN",
      ultimoAcessoEm: new Date(),
    })
  );

  // Alice creates her own doc as USUARIO
  await assertSucceeds(
    aliceDb.doc(`contas_conectadas/${ALICE_UID}`).set({
      userId: ALICE_UID,
      nome: "Alice",
      email: "alice@test.com",
      cargo: "USUARIO",
      ultimoAcessoEm: new Date(),
    })
  );
  await assertSucceeds(aliceDb.doc(`contas_conectadas/${ALICE_UID}`).get());

  // Alice cannot escalate her own cargo to ADMIN
  await assertFails(
    aliceDb.doc(`contas_conectadas/${ALICE_UID}`).update({
      cargo: "ADMIN",
    })
  );

  // Bob creates his own doc, cannot read Alice's or list collection
  await assertSucceeds(
    bobDb.doc(`contas_conectadas/${BOB_UID}`).set({
      userId: BOB_UID,
      nome: "Bob",
      email: "bob@test.com",
      cargo: "USUARIO",
      ultimoAcessoEm: new Date(),
    })
  );
  await assertFails(bobDb.doc(`contas_conectadas/${ALICE_UID}`).get());
  await assertFails(bobDb.collection("contas_conectadas").get());
  await assertFails(
    bobDb.doc(`contas_conectadas/${ALICE_UID}`).set({
      userId: BOB_UID,
      nome: "Spoof",
      email: "bob@test.com",
      cargo: "USUARIO",
      ultimoAcessoEm: new Date(),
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

  // Promoted ADMIN can edit & delete Bob's record and movement
  const bobRegRef = aliceAdminDb.doc(`users/${BOB_UID}/registros_diarios/reg_bob_admin_test`);
  const bobMovRef = aliceAdminDb.doc(`users/${BOB_UID}/registros_diarios/reg_bob_admin_test/movimentacoes/mov_bob_1`);
  await assertSucceeds(bobRegRef.update({ setor: "Encaixotamento", atualizadoEm: new Date() }));
  await assertSucceeds(bobMovRef.update({ quantidade: 220 }));
  await assertSucceeds(bobMovRef.delete());
  await assertSucceeds(bobRegRef.delete());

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

test("Global /setores/{setorId}: any signed-in user (DEV, ADMIN, USUARIO) can add, edit, and delete sectors", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertFails(unauthDb.collection("setores").get());
  await assertFails(
    unauthDb.doc("setores/padrao_cozinha").set({
      userId: ALICE_UID,
      nome: "Cozinha",
      criadoEm: new Date(),
      atualizadoEm: new Date(),
    })
  );

  // Alice creates a shared sector
  await assertSucceeds(
    aliceDb.doc("setores/padrao_cozinha").set({
      userId: ALICE_UID,
      nome: "Cozinha",
      criadoEm: new Date(),
      atualizadoEm: new Date(),
    })
  );

  // One-time seed flag creation succeeds for signed-in user
  await assertSucceeds(
    aliceDb.doc("configuracoes/setores_seed").set({
      initialized: true,
      atualizadoEm: new Date(),
    })
  );

  // Bob (regular USUARIO) can list, edit nome, and delete the shared sector
  await assertSucceeds(bobDb.collection("setores").get());
  await assertSucceeds(
    bobDb.doc("setores/padrao_cozinha").update({
      nome: "Cozinha Industrial",
      atualizadoEm: new Date(),
    })
  );
  // Cannot alter userId on update
  await assertFails(
    bobDb.doc("setores/padrao_cozinha").update({
      userId: BOB_UID,
      nome: "Spoof",
      atualizadoEm: new Date(),
    })
  );
  await assertSucceeds(bobDb.doc("setores/padrao_cozinha").delete());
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
});
