const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const OWNER_UID = "owner_uid_1";
const STAFF_UID = "staff_uid_2";
const CUSTOMER_UID = "customer_uid_3";
const OTHER_UID = "other_uid_4";
const RIDER_UID = "rider_uid_5";
const BOOTSTRAP_EMAIL = "adilmehboobwalana117@gmail.com";
const OWNER_CRED_HASH = "a1b2c3d4e5f60718293a4b5c6d7e8f90a1b2c3d4e5f60718293a4b5c6d7e8f90";
const STAFF_CRED_HASH = "f0e1d2c3b4a5968778695a4b3c2d1e0ff0e1d2c3b4a5968778695a4b3c2d1e0f";
const RIDER_CRED_HASH = "1234567890abcdef1234567890abcdef1234567890abcdef1234567890abcdef";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function ts(offsetMs = -2000) {
  return new Date(Date.now() + offsetMs);
}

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

async function seedOwnerAndStaff() {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const now = ts(-10000);
    await db.collection("restaurantConfig").doc("oak_and_smoke").set({
      restaurantName: "Oak & Smoke Restaurant Hasilpur",
      currency: "PKR",
      ownerUid: OWNER_UID,
      ownerInitialized: true,
      autoPrintDailyReport: false,
      loyaltyEarnPer100Pkr: 1,
      loyaltyPointValuePkr: 5,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("staffCredentials").doc(OWNER_CRED_HASH).set({
      staffDocId: "owner_master",
      staffId: "OS-001",
      roleTier: "OWNER",
      active: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("staffCredentials").doc(STAFF_CRED_HASH).set({
      staffDocId: "staff_grill_1",
      staffId: "OS-102",
      roleTier: "STAFF",
      active: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("roleGrants").doc(OWNER_UID).set({
      userId: OWNER_UID,
      role: "OWNER",
      staffDocId: "owner_master",
      staffId: "OS-001",
      credHash: OWNER_CRED_HASH,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("roleGrants").doc(STAFF_UID).set({
      userId: STAFF_UID,
      role: "STAFF",
      staffDocId: "staff_grill_1",
      staffId: "OS-102",
      credHash: STAFF_CRED_HASH,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("staffMembers").doc("staff_grill_1").set({
      staffId: "OS-102",
      fullName: "Bilal Grill Master",
      roleTier: "STAFF",
      credHash: STAFF_CRED_HASH,
      linkedUid: STAFF_UID,
      monthlySalaryPkr: 45000,
      salaryStatus: "PENDING",
      loyaltyPoints: 120,
      shiftSummary: "Evening 4 PM - 12 AM",
      scheduleDays: "Mon, Tue, Wed, Thu, Fri, Sat",
      ordersHandledCount: 5,
      active: true,
      createdAt: now,
      updatedAt: now,
    });
  });
}

test("Unauthenticated requests are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("menuItems").where("catalogType", "==", "MENU").get());
  await assertFails(unauthDb.collection("orders").where("userId", "==", CUSTOMER_UID).get());
  await assertFails(unauthDb.collection("users").doc(CUSTOMER_UID).get());
  await assertFails(unauthDb.collection("expenses").get());
});

test("First-time atomic Owner initialization succeeds once and cannot be hijacked later", async () => {
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const now = ts(-3000);
  const batch = ownerDb.batch();

  batch.set(ownerDb.collection("restaurantConfig").doc("oak_and_smoke"), {
    restaurantName: "Oak & Smoke Restaurant Hasilpur",
    currency: "PKR",
    ownerUid: OWNER_UID,
    ownerInitialized: true,
    autoPrintDailyReport: false,
    loyaltyEarnPer100Pkr: 1,
    loyaltyPointValuePkr: 5,
    createdAt: now,
    updatedAt: now,
  });
  batch.set(ownerDb.collection("roleGrants").doc(OWNER_UID), {
    userId: OWNER_UID,
    role: "OWNER",
    staffDocId: "owner_master",
    staffId: "OS-001",
    credHash: OWNER_CRED_HASH,
    createdAt: now,
    updatedAt: now,
  });
  batch.set(ownerDb.collection("staffCredentials").doc(OWNER_CRED_HASH), {
    staffDocId: "owner_master",
    staffId: "OS-001",
    roleTier: "OWNER",
    active: true,
    createdAt: now,
    updatedAt: now,
  });
  batch.set(ownerDb.collection("staffMembers").doc("owner_master"), {
    staffId: "OS-001",
    fullName: "Oak & Smoke Owner",
    roleTier: "OWNER",
    credHash: OWNER_CRED_HASH,
    linkedUid: OWNER_UID,
    monthlySalaryPkr: 0,
    salaryStatus: "PAID",
    loyaltyPoints: 0,
    shiftSummary: "Full Operations",
    scheduleDays: "Mon - Sun",
    ordersHandledCount: 0,
    active: true,
    createdAt: now,
    updatedAt: now,
  });
  batch.set(ownerDb.collection("menuItems").doc("mutton_karahi"), {
    catalogType: "MENU",
    name: "Special Mutton Karahi",
    category: "KARAHI",
    description: "Slow-cooked Hasilpur mutton karahi over oak embers.",
    pricePkr: 3200,
    imageKey: "karahi",
    dailySpecial: true,
    available: true,
    spiceLevel: "MEDIUM",
    prepMinutes: 30,
    createdAt: now,
    updatedAt: now,
  });

  await assertSucceeds(batch.commit());

  // Second user cannot self-grant OWNER after initialization
  const attackerDb = testEnv.authenticatedContext(OTHER_UID).firestore();
  await assertFails(
    attackerDb.collection("roleGrants").doc(OTHER_UID).set({
      userId: OTHER_UID,
      role: "OWNER",
      staffDocId: "fake_doc",
      staffId: "OS-999",
      credHash: "deadbeef1234567890",
      createdAt: ts(-1000),
      updatedAt: ts(-1000),
    })
  );
});

test("Email spoofing test: unverified admin email is rejected", async () => {
  await seedOwnerAndStaff();
  const spoofDb = testEnv
    .authenticatedContext("spoof_uid", { email: BOOTSTRAP_EMAIL, email_verified: false })
    .firestore();
  await assertFails(spoofDb.collection("expenses").get());
  await assertFails(spoofDb.collection("users").get());

  const verifiedAdminDb = testEnv
    .authenticatedContext("real_admin_uid", { email: BOOTSTRAP_EMAIL, email_verified: true })
    .firestore();
  await assertSucceeds(verifiedAdminDb.collection("expenses").get());
});

test("Staff ID + Passcode credential proof elevates Staff role securely", async () => {
  await seedOwnerAndStaff();
  const newStaffDb = testEnv.authenticatedContext(OTHER_UID).firestore();

  // Valid credHash lookup and matching roleGrant succeeds
  await assertSucceeds(newStaffDb.collection("staffCredentials").doc(STAFF_CRED_HASH).get());
  await assertSucceeds(
    newStaffDb.collection("roleGrants").doc(OTHER_UID).set({
      userId: OTHER_UID,
      role: "STAFF",
      staffDocId: "staff_grill_1",
      staffId: "OS-102",
      credHash: STAFF_CRED_HASH,
      createdAt: ts(-1000),
      updatedAt: ts(-1000),
    })
  );

  // Attempting to claim OWNER using a STAFF credential hash fails
  const escalateDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  await assertFails(
    escalateDb.collection("roleGrants").doc(CUSTOMER_UID).set({
      userId: CUSTOMER_UID,
      role: "OWNER",
      staffDocId: "staff_grill_1",
      staffId: "OS-102",
      credHash: STAFF_CRED_HASH,
      createdAt: ts(-1000),
      updatedAt: ts(-1000),
    })
  );
});

test("User profiles enforce PII isolation, no self-minting loyalty points, and Owner edits", async () => {
  await seedOwnerAndStaff();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const now = ts(-5000);

  await assertSucceeds(
    custDb.collection("users").doc(CUSTOMER_UID).set({
      userId: CUSTOMER_UID,
      displayName: "Hamza Khan",
      email: "hamza@example.com",
      phone: "03001234567",
      deliveryAddress: "Model Town, Hasilpur",
      roleLabel: "CUSTOMER",
      loyaltyPoints: 0,
      notificationsEnabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user PII read rejected
  await assertFails(otherDb.collection("users").doc(CUSTOMER_UID).get());

  // Customer cannot self-mint loyalty points or add ghost field
  await assertFails(
    custDb.collection("users").doc(CUSTOMER_UID).update({
      loyaltyPoints: 500,
      updatedAt: ts(-1000),
    })
  );
  await assertFails(
    custDb.collection("users").doc(CUSTOMER_UID).update({
      displayName: "Hamza",
      isVerified: true,
      updatedAt: ts(-1000),
    })
  );

  // Owner can edit customer loyalty points
  await assertSucceeds(
    ownerDb.collection("users").doc(CUSTOMER_UID).update({
      loyaltyPoints: 250,
      updatedAt: ts(-1000),
    })
  );

  // Customer can redeem (decrease) their own loyalty points at checkout
  await assertSucceeds(
    custDb.collection("users").doc(CUSTOMER_UID).update({
      loyaltyPoints: 200,
      updatedAt: ts(-500),
    })
  );
});

test("COD Orders enforce customer isolation, Staff status updates, and terminal state lock", async () => {
  await seedOwnerAndStaff();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const now = ts(-5000);

  // Customer creates valid COD order with mandatory GPS location attached
  await assertSucceeds(
    custDb.collection("orders").doc("order_101").set({
      orderNumber: "OS-1001",
      userId: CUSTOMER_UID,
      customerName: "Hamza Khan",
      customerPhone: "03001234567",
      deliveryAddress: "Main Bazar Hasilpur",
      customerLat: 29.6968,
      customerLng: 72.5535,
      locationLabel: "Main Bazar, Hasilpur",
      hasLocation: true,
      itemsSummary: "1x Mutton Karahi, 2x Garlic Naan",
      itemCount: 3,
      subtotalPkr: 3400,
      loyaltyPointsRedeemed: 0,
      discountPkr: 0,
      totalPkr: 3400,
      paymentMethod: "COD",
      status: "PLACED",
      handledByStaffId: "",
      notes: "Extra ginger",
      dateKey: "2026-11-23",
      monthKey: "2026-11",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Customer COD order WITHOUT GPS location attached MUST FAIL
  await assertFails(
    custDb.collection("orders").doc("order_no_loc").set({
      orderNumber: "OS-1099",
      userId: CUSTOMER_UID,
      customerName: "Hamza Khan",
      customerPhone: "03001234567",
      deliveryAddress: "Main Bazar Hasilpur",
      hasLocation: false,
      itemsSummary: "1x Mutton Karahi",
      itemCount: 1,
      subtotalPkr: 3600,
      loyaltyPointsRedeemed: 0,
      discountPkr: 0,
      totalPkr: 3600,
      paymentMethod: "COD",
      status: "PLACED",
      handledByStaffId: "",
      notes: "",
      dateKey: "2026-11-23",
      monthKey: "2026-11",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Filtered query succeeds for owner of order; unfiltered fails for customer
  await assertSucceeds(custDb.collection("orders").where("userId", "==", CUSTOMER_UID).get());
  await assertFails(custDb.collection("orders").get());
  await assertFails(otherDb.collection("orders").doc("order_101").get());

  // Staff updates status through pipeline to DELIVERED
  await assertSucceeds(
    staffDb.collection("orders").doc("order_101").update({
      status: "GRILLING",
      handledByStaffId: "OS-102",
      updatedAt: ts(-2000),
    })
  );
  await assertSucceeds(
    staffDb.collection("orders").doc("order_101").update({
      status: "DELIVERED",
      handledByStaffId: "OS-102",
      updatedAt: ts(-1500),
    })
  );

  // Terminal state lock: Staff cannot mutate DELIVERED order, but Owner can override
  await assertFails(
    staffDb.collection("orders").doc("order_101").update({
      status: "CANCELLED",
      handledByStaffId: "OS-102",
      updatedAt: ts(-1000),
    })
  );
  await assertSucceeds(
    ownerDb.collection("orders").doc("order_101").update({
      notes: "Confirmed COD cash received",
      updatedAt: ts(-500),
    })
  );

  // Staff can take a Dine-In order and send directly to Kitchen (status: GRILLING)
  await assertSucceeds(
    staffDb.collection("orders").doc("order_pos_201").set({
      orderNumber: "OS-2001",
      userId: STAFF_UID,
      customerName: "Walk-in Guest",
      customerPhone: "",
      deliveryAddress: "Dine-In",
      orderType: "DINE_IN",
      tableLabel: "Table 4",
      itemsSummary: "1x Mutton Karahi, 3x Garlic Naan",
      itemsDetail: "1||Mutton Karahi||3600||3600\n3||Garlic Naan||140||420",
      itemCount: 4,
      subtotalPkr: 4020,
      loyaltyPointsRedeemed: 0,
      discountPkr: 0,
      totalPkr: 4020,
      paymentMethod: "CASH_COUNTER",
      status: "GRILLING",
      handledByStaffId: "OS-102",
      notes: "Less spicy",
      dateKey: "2026-11-23",
      monthKey: "2026-11",
      createdAt: ts(-1000),
      updatedAt: ts(-1000),
    })
  );

  // Kitchen / Staff marks order READY
  await assertSucceeds(
    staffDb.collection("orders").doc("order_pos_201").update({
      status: "READY",
      handledByStaffId: "OS-102",
      updatedAt: ts(-500),
    })
  );

  // Customer CAN place a QR Table Dine-In order directly from their table (no GPS required)
  await assertSucceeds(
    custDb.collection("orders").doc("order_qr_table_7").set({
      orderNumber: "OS-2007",
      userId: CUSTOMER_UID,
      customerName: "Hamza Khan",
      customerPhone: "",
      deliveryAddress: "Dine-In · Table 7",
      orderType: "DINE_IN",
      tableLabel: "Table 7",
      hasLocation: false,
      itemsSummary: "1x Oak Smoked Mutton Karahi (Half)",
      itemsDetail: "1||Oak Smoked Mutton Karahi (Half)||2850||2850",
      itemCount: 1,
      subtotalPkr: 2850,
      loyaltyPointsRedeemed: 0,
      discountPkr: 0,
      totalPkr: 2850,
      paymentMethod: "CASH_COUNTER",
      status: "PLACED",
      handledByStaffId: "",
      notes: "Serve hot on charcoal",
      dateKey: "2026-11-23",
      monthKey: "2026-11",
      createdAt: ts(-600),
      updatedAt: ts(-600),
    })
  );

  // Customer CANNOT place a DINE_IN order with an empty tableLabel
  await assertFails(
    custDb.collection("orders").doc("order_qr_no_table").set({
      orderNumber: "OS-2008",
      userId: CUSTOMER_UID,
      customerName: "Hamza Khan",
      customerPhone: "",
      deliveryAddress: "Dine-In",
      orderType: "DINE_IN",
      tableLabel: "",
      hasLocation: false,
      itemsSummary: "1x Tikka",
      itemsDetail: "1||Tikka||620||620",
      itemCount: 1,
      subtotalPkr: 620,
      loyaltyPointsRedeemed: 0,
      discountPkr: 0,
      totalPkr: 620,
      paymentMethod: "CASH_COUNTER",
      status: "PLACED",
      handledByStaffId: "",
      notes: "",
      dateKey: "2026-11-23",
      monthKey: "2026-11",
      createdAt: ts(-550),
      updatedAt: ts(-550),
    })
  );

  // Customer cannot bypass PLACED status or send direct to GRILLING
  await assertFails(
    custDb.collection("orders").doc("order_hack_202").set({
      orderNumber: "OS-2002",
      userId: CUSTOMER_UID,
      customerName: "Hamza",
      customerPhone: "03001234567",
      deliveryAddress: "Hasilpur",
      orderType: "DINE_IN",
      tableLabel: "Table 1",
      itemsSummary: "1x Tikka",
      itemsDetail: "1||Tikka||620||620",
      itemCount: 1,
      subtotalPkr: 620,
      loyaltyPointsRedeemed: 0,
      discountPkr: 0,
      totalPkr: 620,
      paymentMethod: "CASH_COUNTER",
      status: "GRILLING",
      handledByStaffId: "",
      notes: "",
      dateKey: "2026-11-23",
      monthKey: "2026-11",
      createdAt: ts(-500),
      updatedAt: ts(-500),
    })
  );
});

test("Menu, Inventory, Expenses, Staff Salaries, Feedback & Notifications respect tiered RBAC", async () => {
  await seedOwnerAndStaff();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const now = ts(-4000);

  // Owner adds menu item with 4 product varieties; customer reads filtered menu
  await assertSucceeds(
    ownerDb.collection("menuItems").doc("bbq_platter").set({
      catalogType: "MENU",
      name: "Oak & Smoke Royal BBQ Platter",
      category: "PLATTERS",
      description: "Chicken Tikka, Malai Boti, Seekh Kebabs, Garlic Naan & Raita.",
      pricePkr: 2450,
      varietiesDetail: "Solo (2P)||2450\nStandard (4P)||4450\nLarge (6P)||6450\nRoyal Feast (8P)||8400",
      imageKey: "platter",
      dailySpecial: true,
      available: true,
      spiceLevel: "MEDIUM",
      prepMinutes: 25,
      createdAt: now,
      updatedAt: now,
    })
  );
  // Oversized varietiesDetail (>600 chars) is rejected
  await assertFails(
    ownerDb.collection("menuItems").doc("bad_varieties").set({
      catalogType: "MENU",
      name: "Oversized Dish",
      category: "BBQ",
      description: "Test description.",
      pricePkr: 500,
      varietiesDetail: "V".repeat(650),
      imageKey: "kebabs",
      dailySpecial: false,
      available: true,
      spiceLevel: "MILD",
      prepMinutes: 15,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(custDb.collection("menuItems").where("catalogType", "==", "MENU").get());
  await assertFails(custDb.collection("menuItems").doc("bbq_platter").update({ pricePkr: 100, updatedAt: ts(-1000) }));

  // Inventory: Owner creates, Staff adjusts quantity, Customer denied
  await assertSucceeds(
    ownerDb.collection("inventory").doc("oak_charcoal").set({
      name: "Seasoned Oak Charcoal",
      category: "FUEL_CHARCOAL",
      quantity: 40,
      unit: "kg",
      minThreshold: 15,
      unitCostPkr: 180,
      updatedByUid: OWNER_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    staffDb.collection("inventory").doc("oak_charcoal").update({
      quantity: 35,
      updatedByUid: STAFF_UID,
      updatedAt: ts(-1000),
    })
  );
  await assertFails(custDb.collection("inventory").get());

  // Expenses: Owner allowed, Staff & Customer denied
  await assertSucceeds(
    ownerDb.collection("expenses").doc("exp_1").set({
      title: "Fresh Mutton Supply",
      category: "INGREDIENTS",
      amountPkr: 18500,
      dateKey: "2026-11-23",
      monthKey: "2026-11",
      notes: "Morning butcher delivery",
      recordedByUid: OWNER_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(staffDb.collection("expenses").get());
  await assertFails(custDb.collection("expenses").get());

  // Staff Member: Staff can read own profile, cannot edit own salary; Owner can edit salary & loyalty
  await assertSucceeds(staffDb.collection("staffMembers").where("linkedUid", "==", STAFF_UID).get());
  await assertFails(
    staffDb.collection("staffMembers").doc("staff_grill_1").update({
      monthlySalaryPkr: 90000,
      updatedAt: ts(-1000),
    })
  );
  await assertSucceeds(
    ownerDb.collection("staffMembers").doc("staff_grill_1").update({
      monthlySalaryPkr: 50000,
      loyaltyPoints: 200,
      salaryStatus: "PAID",
      updatedAt: ts(-1000),
    })
  );

  // Feedback: Customer submits, Staff replies
  await assertSucceeds(
    custDb.collection("feedback").doc("fb_1").set({
      userId: CUSTOMER_UID,
      customerName: "Hamza Khan",
      rating: 5,
      category: "FOOD",
      comment: "Best smoked mutton karahi in Hasilpur!",
      staffReply: "",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    staffDb.collection("feedback").doc("fb_1").update({
      staffReply: "Thank you Hamza! See you again at Oak & Smoke.",
      updatedAt: ts(-500),
    })
  );

  // Notifications: Customer reads own & broadcast; Staff sends order update
  await assertSucceeds(
    staffDb.collection("notifications").doc("notif_1").set({
      targetUid: CUSTOMER_UID,
      audience: "USER",
      title: "Order On The Grill",
      message: "Your Mutton Karahi is now sizzling over oak embers.",
      type: "ORDER",
      read: false,
      createdByUid: STAFF_UID,
      createdAt: ts(-1000),
    })
  );
  await assertSucceeds(custDb.collection("notifications").where("targetUid", "==", CUSTOMER_UID).get());
  await assertSucceeds(custDb.collection("notifications").doc("notif_1").update({ read: true }));
});

test("Dining Tables allow Owner/Manager full management, Staff availability toggle, and Customer read-only", async () => {
  await seedOwnerAndStaff();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const now = ts(-3000);

  // Owner creates a new table
  await assertSucceeds(
    ownerDb.collection("diningTables").doc("table_9").set({
      catalogType: "TABLE",
      label: "Table 9",
      zone: "CHARCOAL_HALL",
      capacity: 6,
      available: true,
      displayOrder: 9,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Customer and Staff can list tables with catalogType == TABLE
  await assertSucceeds(custDb.collection("diningTables").where("catalogType", "==", "TABLE").get());
  await assertSucceeds(staffDb.collection("diningTables").where("catalogType", "==", "TABLE").get());

  // Customer cannot create or edit tables
  await assertFails(
    custDb.collection("diningTables").doc("table_hack").set({
      catalogType: "TABLE",
      label: "Hack Table",
      zone: "CHARCOAL_HALL",
      capacity: 4,
      available: true,
      displayOrder: 10,
      createdAt: ts(-1000),
      updatedAt: ts(-1000),
    })
  );
  await assertFails(
    custDb.collection("diningTables").doc("table_9").update({
      available: false,
      updatedAt: ts(-1000),
    })
  );

  // Staff can toggle availability, but cannot rename or delete
  await assertSucceeds(
    staffDb.collection("diningTables").doc("table_9").update({
      available: false,
      updatedAt: ts(-1000),
    })
  );
  await assertFails(
    staffDb.collection("diningTables").doc("table_9").update({
      label: "Renamed by Staff",
      updatedAt: ts(-500),
    })
  );
  await assertFails(staffDb.collection("diningTables").doc("table_9").delete());

  // Owner can edit and delete tables
  await assertSucceeds(
    ownerDb.collection("diningTables").doc("table_9").update({
      label: "VIP Table 9",
      capacity: 8,
      available: true,
      updatedAt: ts(-500),
    })
  );
  await assertSucceeds(ownerDb.collection("diningTables").doc("table_9").delete());
});

test("Rider role can fetch customer GPS orders, receive RIDER_READY alerts, deliver COD orders, and stays isolated from Admin data", async () => {
  await seedOwnerAndStaff();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const riderDb = testEnv.authenticatedContext(RIDER_UID).firestore();
  const now = ts(-3000);

  // Owner registers a Rider in staffMembers + staffCredentials
  await assertSucceeds(
    ownerDb.collection("staffMembers").doc("rider_1").set({
      staffId: "RD-101",
      fullName: "Usman Rider",
      roleTier: "RIDER",
      phone: "0301-9876543",
      vehicleInfo: "Honda CD-70 · LHR-4412",
      credHash: RIDER_CRED_HASH,
      linkedUid: "",
      monthlySalaryPkr: 32000,
      salaryStatus: "PENDING",
      loyaltyPoints: 0,
      shiftSummary: "5 PM - 1 AM",
      scheduleDays: "Mon - Sun",
      ordersHandledCount: 0,
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    ownerDb.collection("staffCredentials").doc(RIDER_CRED_HASH).set({
      staffDocId: "rider_1",
      staffId: "RD-101",
      roleTier: "RIDER",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Rider elevates using valid Rider ID + Passcode hash
  await assertSucceeds(
    riderDb.collection("roleGrants").doc(RIDER_UID).set({
      userId: RIDER_UID,
      role: "RIDER",
      staffDocId: "rider_1",
      staffId: "RD-101",
      credHash: RIDER_CRED_HASH,
      createdAt: ts(-2000),
      updatedAt: ts(-2000),
    })
  );

  // Customer places COD order with GPS coordinates
  await assertSucceeds(
    custDb.collection("orders").doc("order_rider_1").set({
      orderNumber: "OS-7701",
      userId: CUSTOMER_UID,
      orderType: "COD_DELIVERY",
      tableLabel: "",
      customerName: "Zainab Ali",
      customerPhone: "03009998877",
      deliveryAddress: "Satellite Town, Hasilpur",
      customerLat: 29.7012,
      customerLng: 72.5610,
      locationLabel: "Satellite Town, Hasilpur",
      hasLocation: true,
      itemsSummary: "1x Royal BBQ Platter",
      itemsDetail: "1||Royal BBQ Platter||4450||4450",
      itemCount: 1,
      subtotalPkr: 4450,
      loyaltyPointsRedeemed: 0,
      discountPkr: 0,
      totalPkr: 4450,
      paymentMethod: "COD",
      status: "PLACED",
      handledByStaffId: "",
      notes: "Ring doorbell",
      dateKey: "2026-11-23",
      monthKey: "2026-11",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Staff marks order READY and sends RIDER_READY alert to riders + customer
  await assertSucceeds(
    staffDb.collection("orders").doc("order_rider_1").update({
      status: "READY",
      handledByStaffId: "OS-102",
      assignedRiderId: "RD-101",
      assignedRiderName: "Usman Rider",
      assignedRiderPhone: "0301-9876543",
      updatedAt: ts(-1500),
    })
  );
  await assertSucceeds(
    staffDb.collection("notifications").doc("notif_rider_ready").set({
      targetUid: "ROLE_RIDER",
      audience: "RIDER",
      title: "ORDER READY: OS-7701",
      message: "Pickup for Zainab Ali at Satellite Town, Hasilpur (GPS attached).",
      type: "RIDER_READY",
      read: false,
      createdByUid: STAFF_UID,
      createdAt: ts(-1400),
    })
  );

  // Rider reads RIDER notifications and fetches order with GPS location
  await assertSucceeds(riderDb.collection("notifications").where("audience", "==", "RIDER").get());
  await assertSucceeds(riderDb.collection("orders").doc("order_rider_1").get());

  // Rider advances order READY -> OUT_FOR_DELIVERY -> DELIVERED
  await assertSucceeds(
    riderDb.collection("orders").doc("order_rider_1").update({
      status: "OUT_FOR_DELIVERY",
      handledByStaffId: "RD-101",
      assignedRiderId: "RD-101",
      assignedRiderName: "Usman Rider",
      assignedRiderPhone: "0301-9876543",
      updatedAt: ts(-1000),
    })
  );
  await assertSucceeds(
    riderDb.collection("orders").doc("order_rider_1").update({
      status: "DELIVERED",
      handledByStaffId: "RD-101",
      updatedAt: ts(-500),
    })
  );

  // Rider cannot read expenses, inventory, or edit menu items
  await assertFails(riderDb.collection("expenses").get());
  await assertFails(riderDb.collection("inventory").get());
});

test("Menu Categories allow Owner/Manager add & remove, custom MenuItem category codes, and Customer read-only", async () => {
  await seedOwnerAndStaff();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = ts(-3000);

  // Unauthenticated access denied
  await assertFails(unauthDb.collection("menuCategories").where("catalogType", "==", "CATEGORY").get());

  // Owner creates custom category "HANDI"
  await assertSucceeds(
    ownerDb.collection("menuCategories").doc("cat_handi").set({
      catalogType: "CATEGORY",
      code: "HANDI",
      displayLabel: "Matka Handi",
      displayOrder: 6,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Invalid lowercase category code rejected
  await assertFails(
    ownerDb.collection("menuCategories").doc("cat_bad").set({
      catalogType: "CATEGORY",
      code: "bad code!",
      displayLabel: "Bad Code",
      displayOrder: 7,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Owner adds a dish under custom category "HANDI"
  await assertSucceeds(
    ownerDb.collection("menuItems").doc("chicken_matka_handi").set({
      catalogType: "MENU",
      name: "Makhni Matka Handi",
      category: "HANDI",
      description: "Creamy boneless chicken cooked in clay pot.",
      pricePkr: 1650,
      varietiesDetail: "Half||1650\nFull||2950",
      imageKey: "karahi",
      dailySpecial: false,
      available: true,
      spiceLevel: "MEDIUM",
      prepMinutes: 25,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Customer and Staff can read categories, but cannot create or delete them
  await assertSucceeds(custDb.collection("menuCategories").where("catalogType", "==", "CATEGORY").get());
  await assertSucceeds(staffDb.collection("menuCategories").where("catalogType", "==", "CATEGORY").get());
  await assertFails(
    custDb.collection("menuCategories").doc("cat_hack").set({
      catalogType: "CATEGORY",
      code: "HACK",
      displayLabel: "Hack",
      displayOrder: 9,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(staffDb.collection("menuCategories").doc("cat_handi").delete());

  // Owner can remove custom category
  await assertSucceeds(ownerDb.collection("menuCategories").doc("cat_handi").delete());

  // Owner can save HTTPS publicDownloadUrl in restaurantConfig, while non-HTTPS URLs fail
  await assertSucceeds(
    ownerDb.collection("restaurantConfig").doc("oak_and_smoke").update({
      publicDownloadUrl: "https://play.google.com/store/apps/details?id=com.aistudio.oakandsmoke.hsplrk",
      updatedAt: ts(-500),
    })
  );
  await assertFails(
    ownerDb.collection("restaurantConfig").doc("oak_and_smoke").update({
      publicDownloadUrl: "javascript:alert(1)",
      updatedAt: ts(-400),
    })
  );
});

test("Manager has full control over App Control, Loyalty, Discounts, Vendor Expenses, and Hall Tables", async () => {
  await seedOwnerAndStaff();
  const MANAGER_UID = "manager_uid_9";
  const MANAGER_CRED_HASH = "99887766554433221100aabbccddeeff99887766554433221100aabbccddeeff";
  const now = ts(-3000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("roleGrants").doc(MANAGER_UID).set({
      userId: MANAGER_UID,
      role: "MANAGER",
      staffDocId: "mgr_1",
      staffId: "OS-010",
      credHash: MANAGER_CRED_HASH,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(CUSTOMER_UID).set({
      userId: CUSTOMER_UID,
      displayName: "Tariq Customer",
      email: "tariq@example.com",
      phone: "03005556677",
      deliveryAddress: "Hasilpur",
      roleLabel: "CUSTOMER",
      loyaltyPoints: 50,
      notificationsEnabled: true,
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("diningTables").doc("table_1").set({
      catalogType: "TABLE",
      label: "Table 1",
      zone: "CHARCOAL_HALL",
      capacity: 4,
      available: true,
      displayOrder: 1,
      createdAt: now,
      updatedAt: now,
    });
  });

  const mgrDb = testEnv.authenticatedContext(MANAGER_UID).firestore();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();

  // Manager updates App Control Panel, Loyalty Program & Global/Promo Discounts
  await assertSucceeds(
    mgrDb.collection("restaurantConfig").doc("oak_and_smoke").update({
      storeOpen: true,
      storeNoticeBanner: "10% Family Feast Weekend Offer!",
      codDeliveryEnabled: true,
      tableQrOrderingEnabled: true,
      takeawayEnabled: true,
      reservationsEnabled: true,
      deliveryFeePkr: 150,
      freeDeliveryThresholdPkr: 2500,
      minOrderPkr: 500,
      serviceChargePercent: 5,
      incomingOrderAlarmEnabled: true,
      incomingOrderAlarmSeconds: 180,
      loyaltyEnabled: true,
      loyaltyEarnPer100Pkr: 2,
      loyaltyPointValuePkr: 10,
      minOrderForLoyaltyPkr: 500,
      maxLoyaltyRedeemPercent: 40,
      staffLoyaltyPerOrder: 5,
      globalDiscountEnabled: true,
      globalDiscountPercent: 10,
      globalDiscountLabel: "Weekend Special",
      promoCode: "OAK15",
      promoDiscountPercent: 15,
      promoMinOrderPkr: 1500,
      updatedAt: ts(-500),
    })
  );

  // Manager cannot hijack ownerUid
  await assertFails(
    mgrDb.collection("restaurantConfig").doc("oak_and_smoke").update({
      ownerUid: MANAGER_UID,
      updatedAt: ts(-400),
    })
  );

  // Manager can view & edit Customer & Staff loyalty points
  await assertSucceeds(mgrDb.collection("users").get());
  await assertSucceeds(
    mgrDb.collection("users").doc(CUSTOMER_UID).update({
      loyaltyPoints: 300,
      updatedAt: ts(-400),
    })
  );
  await assertSucceeds(
    mgrDb.collection("staffMembers").doc("staff_grill_1").update({
      loyaltyPoints: 250,
      updatedAt: ts(-400),
    })
  );

  // Manager can renumber & move tables between halls
  await assertSucceeds(
    mgrDb.collection("diningTables").doc("table_1").update({
      label: "Family Cabin 101",
      zone: "FAMILY_CABIN",
      capacity: 8,
      updatedAt: ts(-400),
    })
  );

  // Manager can log and update Daily Expenses with Vendor Details
  await assertSucceeds(
    mgrDb.collection("expenses").doc("exp_vendor_1").set({
      title: "Oak Charcoal & Mutton Supply",
      category: "INGREDIENTS",
      amountPkr: 24500,
      vendorName: "Hasilpur Fresh Meat Traders",
      vendorPhone: "0300-7788990",
      invoiceNumber: "INV-2026-88",
      paymentStatus: "CREDIT",
      dateKey: "2026-12-09",
      monthKey: "2026-12",
      notes: "Pay by Friday",
      recordedByUid: MANAGER_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    mgrDb.collection("expenses").doc("exp_vendor_1").update({
      paymentStatus: "PAID",
      updatedAt: ts(-300),
    })
  );

  // Customer cannot write config or read expenses
  await assertFails(
    custDb.collection("restaurantConfig").doc("oak_and_smoke").update({
      globalDiscountPercent: 90,
      updatedAt: ts(-200),
    })
  );
  await assertFails(custDb.collection("expenses").get());
});

test("Staff Duty & 1-Month Attendance System enforces Manager/Owner control and Staff self clock-in/out isolation", async () => {
  await seedOwnerAndStaff();
  const MANAGER_UID = "manager_uid_duty";
  const now = ts(-3000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("roleGrants").doc(MANAGER_UID).set({
      userId: MANAGER_UID,
      role: "MANAGER",
      staffDocId: "mgr_duty",
      staffId: "OS-011",
      credHash: "abcdef1234567890abcdef1234567890abcdef1234567890abcdef1234567890",
      createdAt: now,
      updatedAt: now,
    });
  });

  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const mgrDb = testEnv.authenticatedContext(MANAGER_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();

  // Staff self clocks IN for their own shift
  await assertSucceeds(
    staffDb.collection("staffDutyLogs").doc("staff_grill_1_2026-12-09").set({
      staffDocId: "staff_grill_1",
      staffId: "OS-102",
      staffName: "Bilal Grill Master",
      roleTier: "STAFF",
      linkedUid: STAFF_UID,
      dateKey: "2026-12-09",
      monthKey: "2026-12",
      shiftType: "EVENING",
      status: "PRESENT",
      clockInTime: "16:00",
      clockOutTime: "",
      workedMinutes: 0,
      notes: "On duty at charcoal pit",
      markedByUid: STAFF_UID,
      markedByRole: "STAFF",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Staff self clocks OUT on their own PRESENT record
  await assertSucceeds(
    staffDb.collection("staffDutyLogs").doc("staff_grill_1_2026-12-09").update({
      clockOutTime: "23:55",
      workedMinutes: 475,
      updatedAt: ts(-1500),
    })
  );

  // Staff can list ONLY their own duty logs; unfiltered query fails
  await assertSucceeds(staffDb.collection("staffDutyLogs").where("linkedUid", "==", STAFF_UID).get());
  await assertFails(staffDb.collection("staffDutyLogs").get());

  // Manager marks Staff ABSENT on another date and DAY_OFF on another date
  await assertSucceeds(
    mgrDb.collection("staffDutyLogs").doc("staff_grill_1_2026-12-10").set({
      staffDocId: "staff_grill_1",
      staffId: "OS-102",
      staffName: "Bilal Grill Master",
      roleTier: "STAFF",
      linkedUid: STAFF_UID,
      dateKey: "2026-12-10",
      monthKey: "2026-12",
      shiftType: "EVENING",
      status: "ABSENT",
      clockInTime: "",
      clockOutTime: "",
      workedMinutes: 0,
      notes: "Uninformed absence",
      markedByUid: MANAGER_UID,
      markedByRole: "MANAGER",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    mgrDb.collection("staffDutyLogs").doc("staff_grill_1_2026-12-11").set({
      staffDocId: "staff_grill_1",
      staffId: "OS-102",
      staffName: "Bilal Grill Master",
      roleTier: "STAFF",
      linkedUid: STAFF_UID,
      dateKey: "2026-12-11",
      monthKey: "2026-12",
      shiftType: "EVENING",
      status: "DAY_OFF",
      clockInTime: "",
      clockOutTime: "",
      workedMinutes: 0,
      notes: "Weekly scheduled day off",
      markedByUid: MANAGER_UID,
      markedByRole: "MANAGER",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Staff CANNOT overwrite a Manager-marked ABSENT record to PRESENT!
  await assertFails(
    staffDb.collection("staffDutyLogs").doc("staff_grill_1_2026-12-10").update({
      status: "PRESENT",
      clockInTime: "16:00",
      markedByUid: STAFF_UID,
      markedByRole: "STAFF",
      updatedAt: ts(-500),
    })
  );

  // Manager and Owner can list the full 1-month sheet for all staff
  await assertSucceeds(mgrDb.collection("staffDutyLogs").where("monthKey", "==", "2026-12").get());
  await assertSucceeds(ownerDb.collection("staffDutyLogs").where("monthKey", "==", "2026-12").get());

  // Customer is completely denied
  await assertFails(custDb.collection("staffDutyLogs").get());
  await assertFails(custDb.collection("staffDutyLogs").doc("staff_grill_1_2026-12-09").get());
});

test("Monthly & Daily Salary System enforces Owner/Manager disbursement, Staff self-slip isolation, and Customer denial", async () => {
  await seedOwnerAndStaff();
  const MANAGER_UID = "manager_uid_sal";
  const now = ts(-3000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("roleGrants").doc(MANAGER_UID).set({
      userId: MANAGER_UID,
      role: "MANAGER",
      staffDocId: "mgr_sal",
      staffId: "OS-012",
      credHash: "11223344556677889900aabbccddeeff11223344556677889900aabbccddeeff",
      createdAt: now,
      updatedAt: now,
    });
  });

  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const mgrDb = testEnv.authenticatedContext(MANAGER_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();

  // Owner updates staff pay cycle to DAILY with dailyWagePkr, CNIC ID, and Staff/CNIC photos
  await assertSucceeds(
    ownerDb.collection("staffMembers").doc("staff_grill_1").update({
      salaryCycle: "DAILY",
      dailyWagePkr: 1500,
      monthlySalaryPkr: 45000,
      cnicNumber: "31203-1234567-1",
      profilePhotoBase64: "iVBORw0KGgoAAAANSUhEUgAAAAEAAAAB",
      cnicFrontPhotoBase64: "iVBORw0KGgoAAAANSUhEUgAAAAEAAAAB",
      cnicBackPhotoBase64: "iVBORw0KGgoAAAANSUhEUgAAAAEAAAAB",
      updatedAt: ts(-2000),
    })
  );

  // Manager records a DAILY salary payout for staff_grill_1
  await assertSucceeds(
    mgrDb.collection("staffSalaryPayouts").doc("sal_daily_1").set({
      staffDocId: "staff_grill_1",
      staffId: "OS-102",
      staffName: "Bilal Grill Master",
      roleTier: "STAFF",
      linkedUid: STAFF_UID,
      payCycle: "DAILY",
      periodKey: "2026-12-09",
      dateKey: "2026-12-09",
      monthKey: "2026-12",
      baseAmountPkr: 1500,
      presentDays: 1,
      halfDays: 0,
      absentDays: 0,
      dayOffDays: 0,
      bonusPkr: 200,
      advanceOrDeductionPkr: 0,
      netPaidPkr: 1700,
      paymentMethod: "CASH",
      paymentStatus: "PAID",
      notes: "Evening shift daily wage + rush bonus",
      paidByUid: MANAGER_UID,
      paidByRole: "MANAGER",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Owner records a MONTHLY salary settlement
  await assertSucceeds(
    ownerDb.collection("staffSalaryPayouts").doc("sal_monthly_1").set({
      staffDocId: "staff_grill_1",
      staffId: "OS-102",
      staffName: "Bilal Grill Master",
      roleTier: "STAFF",
      linkedUid: STAFF_UID,
      payCycle: "MONTHLY",
      periodKey: "2026-12",
      dateKey: "2026-12-09",
      monthKey: "2026-12",
      baseAmountPkr: 45000,
      presentDays: 26,
      halfDays: 1,
      absentDays: 1,
      dayOffDays: 2,
      bonusPkr: 1000,
      advanceOrDeductionPkr: 3000,
      netPaidPkr: 43000,
      paymentMethod: "BANK_TRANSFER",
      paymentStatus: "PAID",
      notes: "December monthly settlement",
      paidByUid: OWNER_UID,
      paidByRole: "OWNER",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Staff can read ONLY their own salary slips; unfiltered list or forging a payout fails
  await assertSucceeds(staffDb.collection("staffSalaryPayouts").where("linkedUid", "==", STAFF_UID).get());
  await assertFails(staffDb.collection("staffSalaryPayouts").get());
  await assertFails(
    staffDb.collection("staffSalaryPayouts").doc("sal_fake").set({
      staffDocId: "staff_grill_1",
      staffId: "OS-102",
      staffName: "Bilal Grill Master",
      roleTier: "STAFF",
      linkedUid: STAFF_UID,
      payCycle: "DAILY",
      periodKey: "2026-12-09",
      dateKey: "2026-12-09",
      monthKey: "2026-12",
      baseAmountPkr: 5000,
      presentDays: 1,
      halfDays: 0,
      absentDays: 0,
      dayOffDays: 0,
      bonusPkr: 0,
      advanceOrDeductionPkr: 0,
      netPaidPkr: 5000,
      paymentMethod: "CASH",
      paymentStatus: "PAID",
      notes: "Self payout hack",
      paidByUid: STAFF_UID,
      paidByRole: "MANAGER",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Manager can list all payouts, cannot delete; Owner can delete
  await assertSucceeds(mgrDb.collection("staffSalaryPayouts").get());
  await assertFails(mgrDb.collection("staffSalaryPayouts").doc("sal_daily_1").delete());
  await assertSucceeds(ownerDb.collection("staffSalaryPayouts").doc("sal_daily_1").delete());

  // Customer is completely denied
  await assertFails(custDb.collection("staffSalaryPayouts").get());
  await assertFails(custDb.collection("staffSalaryPayouts").doc("sal_monthly_1").get());
});

test("App Auto-Update broadcast config allows Owner/Manager updates and blocks Customer/Staff", async () => {
  await seedOwnerAndStaff();
  const MANAGER_UID = "manager_uid_update";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const seedNow = ts(-5000);
    await db.collection("roleGrants").doc(MANAGER_UID).set({
      userId: MANAGER_UID,
      role: "MANAGER",
      staffDocId: "mgr_upd",
      staffId: "OS-013",
      credHash: "22334455667788990011aabbccddeeff22334455667788990011aabbccddeeff",
      createdAt: seedNow,
      updatedAt: seedNow,
    });
  });
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const mgrDb = testEnv.authenticatedContext(MANAGER_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const now = ts(-1000);

  // Owner can publish latest app version and mandatory update flag
  await assertSucceeds(
    ownerDb.collection("restaurantConfig").doc("oak_and_smoke").update({
      latestAppVersionCode: 4,
      minSupportedVersionCode: 4,
      latestAppVersionName: "4.0",
      updateReleaseNotes: "Improved background order ringtone & faster POS.",
      forceUpdateRequired: true,
      updatedAt: now,
    })
  );

  // Manager can also update release notes
  await assertSucceeds(
    mgrDb.collection("restaurantConfig").doc("oak_and_smoke").update({
      latestAppVersionCode: 5,
      latestAppVersionName: "5.0",
      forceUpdateRequired: false,
      updatedAt: ts(-500),
    })
  );

  // Invalid versionCode (0) is rejected
  await assertFails(
    ownerDb.collection("restaurantConfig").doc("oak_and_smoke").update({
      latestAppVersionCode: 0,
      updatedAt: ts(-400),
    })
  );

  // Staff and Customer cannot tamper with app update config
  await assertFails(
    staffDb.collection("restaurantConfig").doc("oak_and_smoke").update({
      latestAppVersionCode: 99,
      updatedAt: ts(-300),
    })
  );
  await assertFails(
    custDb.collection("restaurantConfig").doc("oak_and_smoke").update({
      forceUpdateRequired: false,
      updatedAt: ts(-200),
    })
  );
});

test("Tax, Service Charges & Delivery Charges give Owner full control and persist on Dine-In, Online & Takeaway invoices", async () => {
  await seedOwnerAndStaff();
  const MANAGER_UID = "manager_uid_tax";
  const now = ts(-3000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("roleGrants").doc(MANAGER_UID).set({
      userId: MANAGER_UID,
      role: "MANAGER",
      staffDocId: "mgr_tax",
      staffId: "OS-014",
      credHash: "33445566778899001122aabbccddeeff33445566778899001122aabbccddeeff",
      createdAt: now,
      updatedAt: now,
    });
  });

  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const mgrDb = testEnv.authenticatedContext(MANAGER_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();

  // Owner configures full Tax, Service Charge & Delivery Charge controls
  await assertSucceeds(
    ownerDb.collection("restaurantConfig").doc("oak_and_smoke").update({
      taxLabel: "PRA GST",
      dineInTaxEnabled: true,
      dineInTaxPercent: 16,
      dineInServiceChargeEnabled: true,
      serviceChargePercent: 5,
      deliveryFeeEnabled: true,
      deliveryFeePkr: 200,
      freeDeliveryThresholdPkr: 3000,
      deliveryTaxEnabled: true,
      deliveryTaxPercent: 16,
      takeawayTaxEnabled: true,
      takeawayTaxPercent: 8,
      updatedAt: ts(-1500),
    })
  );

  // Manager CANNOT modify Owner-only tax control keys
  await assertFails(
    mgrDb.collection("restaurantConfig").doc("oak_and_smoke").update({
      dineInTaxPercent: 0,
      updatedAt: ts(-1200),
    })
  );
  await assertFails(
    mgrDb.collection("restaurantConfig").doc("oak_and_smoke").update({
      takeawayTaxEnabled: false,
      updatedAt: ts(-1100),
    })
  );

  // Out-of-bounds taxPercent (>50%) is rejected even for Owner
  await assertFails(
    ownerDb.collection("restaurantConfig").doc("oak_and_smoke").update({
      dineInTaxPercent: 75,
      updatedAt: ts(-1000),
    })
  );

  // Dine-In order with Tax (16%) + Service Charge (5%) succeeds
  await assertSucceeds(
    staffDb.collection("orders").doc("order_dinein_tax").set({
      orderNumber: "OS-8801",
      userId: STAFF_UID,
      orderType: "DINE_IN",
      tableLabel: "Table 5",
      customerName: "Dinner Guest",
      customerPhone: "",
      deliveryAddress: "Dine-In · Table 5",
      itemsSummary: "1x Mutton Karahi",
      itemsDetail: "1||Mutton Karahi||2000||2000",
      itemCount: 1,
      subtotalPkr: 2000,
      loyaltyPointsRedeemed: 0,
      discountPkr: 0,
      deliveryFeePkr: 0,
      serviceChargePercent: 5,
      serviceChargePkr: 100,
      taxLabel: "PRA GST",
      taxPercent: 16,
      taxPkr: 320,
      totalPkr: 2420,
      paymentMethod: "CASH_COUNTER",
      status: "GRILLING",
      handledByStaffId: "OS-102",
      notes: "",
      dateKey: "2026-12-09",
      monthKey: "2026-12",
      createdAt: ts(-900),
      updatedAt: ts(-900),
    })
  );

  // Online COD Delivery order with Delivery Fee (200) + Online Tax (16%) succeeds
  await assertSucceeds(
    custDb.collection("orders").doc("order_online_tax").set({
      orderNumber: "OS-8802",
      userId: CUSTOMER_UID,
      orderType: "COD_DELIVERY",
      tableLabel: "",
      customerName: "Online Customer",
      customerPhone: "03001234567",
      deliveryAddress: "Model Town, Hasilpur",
      customerLat: 29.6968,
      customerLng: 72.5535,
      locationLabel: "Model Town, Hasilpur",
      hasLocation: true,
      itemsSummary: "1x BBQ Platter",
      itemsDetail: "1||BBQ Platter||2000||2000",
      itemCount: 1,
      subtotalPkr: 2000,
      loyaltyPointsRedeemed: 0,
      discountPkr: 0,
      deliveryFeePkr: 200,
      serviceChargePercent: 0,
      serviceChargePkr: 0,
      taxLabel: "PRA GST",
      taxPercent: 16,
      taxPkr: 320,
      totalPkr: 2520,
      paymentMethod: "COD",
      status: "PLACED",
      handledByStaffId: "",
      notes: "",
      dateKey: "2026-12-09",
      monthKey: "2026-12",
      createdAt: ts(-800),
      updatedAt: ts(-800),
    })
  );

  // Takeaway order with Takeaway Tax (8%) succeeds
  await assertSucceeds(
    staffDb.collection("orders").doc("order_takeaway_tax").set({
      orderNumber: "OS-8803",
      userId: STAFF_UID,
      orderType: "TAKEAWAY",
      tableLabel: "",
      customerName: "Takeaway Guest",
      customerPhone: "",
      deliveryAddress: "Takeaway Counter",
      itemsSummary: "1x Chicken Karahi",
      itemsDetail: "1||Chicken Karahi||1000||1000",
      itemCount: 1,
      subtotalPkr: 1000,
      loyaltyPointsRedeemed: 0,
      discountPkr: 0,
      deliveryFeePkr: 0,
      serviceChargePercent: 0,
      serviceChargePkr: 0,
      taxLabel: "PRA GST",
      taxPercent: 8,
      taxPkr: 80,
      totalPkr: 1080,
      paymentMethod: "CASH_COUNTER",
      status: "GRILLING",
      handledByStaffId: "OS-102",
      notes: "",
      dateKey: "2026-12-09",
      monthKey: "2026-12",
      createdAt: ts(-700),
      updatedAt: ts(-700),
    })
  );

  // Negative taxPkr is rejected
  await assertFails(
    staffDb.collection("orders").doc("order_bad_tax").set({
      orderNumber: "OS-8804",
      userId: STAFF_UID,
      orderType: "TAKEAWAY",
      tableLabel: "",
      customerName: "Bad Tax",
      customerPhone: "",
      deliveryAddress: "Takeaway",
      itemsSummary: "1x Chicken Karahi",
      itemCount: 1,
      subtotalPkr: 1000,
      loyaltyPointsRedeemed: 0,
      discountPkr: 0,
      taxPkr: -50,
      totalPkr: 950,
      paymentMethod: "CASH_COUNTER",
      status: "GRILLING",
      handledByStaffId: "OS-102",
      notes: "",
      dateKey: "2026-12-09",
      monthKey: "2026-12",
      createdAt: ts(-600),
      updatedAt: ts(-600),
    })
  );
});

test("Dish & Category photos, Restaurant/Delivery hours, Staff auto-lock/timed access, and Owner customer/staff blocking enforce rules", async () => {
  await seedOwnerAndStaff();
  const MANAGER_UID = "manager_uid_hours";
  const now = ts(-4000);

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("roleGrants").doc(MANAGER_UID).set({
      userId: MANAGER_UID,
      role: "MANAGER",
      staffDocId: "mgr_hours",
      staffId: "OS-015",
      credHash: "44556677889900112233aabbccddeeff44556677889900112233aabbccddeeff",
      createdAt: now,
      updatedAt: now,
    });
    await db.collection("users").doc(CUSTOMER_UID).set({
      userId: CUSTOMER_UID,
      displayName: "Blocked Candidate",
      email: "cand@example.com",
      phone: "03001112233",
      deliveryAddress: "Hasilpur",
      roleLabel: "CUSTOMER",
      loyaltyPoints: 0,
      notificationsEnabled: true,
      blocked: false,
      blockedReason: "",
      createdAt: now,
      updatedAt: now,
    });
  });

  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const mgrDb = testEnv.authenticatedContext(MANAGER_UID).firestore();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();

  // Owner & Manager can attach photoBase64 to Menu Categories and Dishes
  await assertSucceeds(
    mgrDb.collection("menuCategories").doc("cat_photo_1").set({
      catalogType: "CATEGORY",
      code: "STEAKS",
      displayLabel: "Charcoal Steaks",
      displayOrder: 7,
      photoBase64: "/9j/4AAQSkZJRgABAQAAAQABAAD/",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    mgrDb.collection("menuItems").doc("dish_photo_1").set({
      catalogType: "MENU",
      name: "Oak Smoked Ribeye",
      category: "STEAKS",
      description: "Flame-seared steak.",
      pricePkr: 2400,
      imageKey: "platter",
      photoBase64: "/9j/4AAQSkZJRgABAQAAAQABAAD/",
      dailySpecial: true,
      available: true,
      spiceLevel: "MEDIUM",
      prepMinutes: 25,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Owner configures Restaurant Open/Close, Delivery Hours, and Staff Auto-Lock / Time Permission
  await assertSucceeds(
    ownerDb.collection("restaurantConfig").doc("oak_and_smoke").update({
      restaurantOpenMinutes: 720,
      restaurantCloseMinutes: 60,
      deliveryStartMinutes: 780,
      deliveryEndMinutes: 1410,
      deliveryTimeEnforced: true,
      staffAutoLockEnabled: true,
      staffAutoLockGraceMinutes: 60,
      staffRequireOwnerTimePermission: true,
      updatedAt: ts(-2000),
    })
  );

  // Manager can update open/close & delivery hours, but CANNOT change Owner-only staff lock settings
  await assertSucceeds(
    mgrDb.collection("restaurantConfig").doc("oak_and_smoke").update({
      deliveryStartMinutes: 750,
      deliveryEndMinutes: 1380,
      updatedAt: ts(-1800),
    })
  );
  await assertFails(
    mgrDb.collection("restaurantConfig").doc("oak_and_smoke").update({
      staffAutoLockEnabled: false,
      updatedAt: ts(-1700),
    })
  );
  await assertFails(
    mgrDb.collection("restaurantConfig").doc("oak_and_smoke").update({
      staffRequireOwnerTimePermission: false,
      updatedAt: ts(-1600),
    })
  );

  // Owner grants timed access & blocks/unblocks staff member
  await assertSucceeds(
    ownerDb.collection("staffMembers").doc("staff_grill_1").update({
      accessGrantStartMillis: Date.now(),
      accessGrantUntilMillis: Date.now() + 7200000,
      allowedStartMinutes: 720,
      allowedEndMinutes: 1430,
      accessGrantedByNote: "2h overtime granted by Owner",
      blocked: false,
      blockedReason: "",
      updatedAt: ts(-1500),
    })
  );
  await assertSucceeds(
    ownerDb.collection("staffMembers").doc("staff_grill_1").update({
      blocked: true,
      blockedReason: "Suspended by Owner",
      active: false,
      updatedAt: ts(-1400),
    })
  );

  // Owner blocks Customer -> Customer is blocked from placing new orders or reservations and cannot self-unblock
  await assertSucceeds(
    ownerDb.collection("users").doc(CUSTOMER_UID).update({
      blocked: true,
      blockedReason: "Fake COD orders",
      updatedAt: ts(-1300),
    })
  );
  await assertFails(
    custDb.collection("users").doc(CUSTOMER_UID).update({
      blocked: false,
      updatedAt: ts(-1200),
    })
  );
  await assertFails(
    custDb.collection("orders").doc("order_blocked_cust").set({
      orderNumber: "OS-9901",
      userId: CUSTOMER_UID,
      orderType: "COD_DELIVERY",
      tableLabel: "",
      customerName: "Blocked Candidate",
      customerPhone: "03001112233",
      deliveryAddress: "Hasilpur",
      customerLat: 29.6968,
      customerLng: 72.5535,
      locationLabel: "Hasilpur",
      hasLocation: true,
      itemsSummary: "1x Karahi",
      itemCount: 1,
      subtotalPkr: 1500,
      loyaltyPointsRedeemed: 0,
      discountPkr: 0,
      totalPkr: 1500,
      paymentMethod: "COD",
      status: "PLACED",
      handledByStaffId: "",
      notes: "",
      dateKey: "2026-12-09",
      monthKey: "2026-12",
      createdAt: ts(-1100),
      updatedAt: ts(-1100),
    })
  );
  await assertFails(
    custDb.collection("reservations").doc("res_blocked_cust").set({
      userId: CUSTOMER_UID,
      customerName: "Blocked Candidate",
      customerPhone: "03001112233",
      partySize: 4,
      dateLabel: "2026-12-10",
      timeSlot: "08:00 PM",
      seatingZone: "CHARCOAL_HALL",
      status: "PENDING",
      specialNotes: "",
      createdAt: ts(-1100),
      updatedAt: ts(-1100),
    })
  );

  // Owner unblocks Customer -> Customer can place reservations again
  await assertSucceeds(
    ownerDb.collection("users").doc(CUSTOMER_UID).update({
      blocked: false,
      blockedReason: "",
      updatedAt: ts(-1000),
    })
  );
  await assertSucceeds(
    custDb.collection("reservations").doc("res_unblocked_cust").set({
      userId: CUSTOMER_UID,
      customerName: "Blocked Candidate",
      customerPhone: "03001112233",
      partySize: 4,
      dateLabel: "2026-12-10",
      timeSlot: "08:00 PM",
      seatingZone: "CHARCOAL_HALL",
      status: "PENDING",
      specialNotes: "",
      createdAt: ts(-900),
      updatedAt: ts(-900),
    })
  );
});

test("Call & WhatsApp Orders: Location Link Paste, Manual Address Edit & All-Rider Pickup Alerts", async () => {
  await seedOwnerAndStaff();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const riderDb = testEnv.authenticatedContext(RIDER_UID).firestore();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("roleGrants").doc(RIDER_UID).set({
      userId: RIDER_UID,
      role: "RIDER",
      staffDocId: "rider_1",
      staffId: "RD-101",
      credHash: "r".repeat(64),
      createdAt: ts(-5000),
      updatedAt: ts(-5000),
    });
  });

  // 1. Staff creates a WHATSAPP COD order with pasted Google Maps location link and immediate rider pickup alert
  await assertSucceeds(
    staffDb.collection("orders").doc("order_whatsapp_1").set({
      orderNumber: "OS-7701",
      userId: STAFF_UID,
      orderType: "COD_DELIVERY",
      orderChannel: "WHATSAPP",
      tableLabel: "",
      customerName: "Bilal Ahmed",
      customerPhone: "0301-9876543",
      deliveryAddress: "Model Town B, Hasilpur",
      locationLink: "https://maps.app.goo.gl/OakSmokePin123",
      customerLat: 29.6922,
      customerLng: 72.5457,
      locationLabel: "Pasted Location Pin",
      hasLocation: true,
      assignedRiderId: "",
      assignedRiderName: "",
      assignedRiderPhone: "",
      riderAlertRequested: true,
      riderAlertCount: 1,
      itemsSummary: "1x Oak Smoked Mutton Karahi (Full)",
      itemsDetail: "1||Oak Smoked Mutton Karahi (Full)||4800||4800",
      itemCount: 1,
      subtotalPkr: 4800,
      loyaltyPointsRedeemed: 0,
      discountPkr: 0,
      discountLabel: "",
      promoCode: "",
      deliveryFeePkr: 150,
      serviceChargePercent: 0,
      serviceChargePkr: 0,
      taxLabel: "",
      taxPercent: 0,
      taxPkr: 0,
      totalPkr: 4950,
      paymentMethod: "COD",
      status: "GRILLING",
      handledByStaffId: "OS-102",
      notes: "WhatsApp personal number order",
      dateKey: "2026-12-12",
      monthKey: "2026-12",
      createdAt: ts(-2000),
      updatedAt: ts(-2000),
    })
  );

  // 2. Malicious javascript: scheme in locationLink is strictly rejected
  await assertFails(
    staffDb.collection("orders").doc("order_bad_link").set({
      orderNumber: "OS-7702",
      userId: STAFF_UID,
      orderType: "COD_DELIVERY",
      orderChannel: "CALL",
      tableLabel: "",
      customerName: "Bad Link Test",
      customerPhone: "0301-1112223",
      deliveryAddress: "Hasilpur",
      locationLink: "javascript:alert(1)",
      customerLat: 0.0,
      customerLng: 0.0,
      locationLabel: "",
      hasLocation: false,
      riderAlertRequested: false,
      riderAlertCount: 0,
      itemsSummary: "1x Tikka",
      itemCount: 1,
      subtotalPkr: 600,
      loyaltyPointsRedeemed: 0,
      discountPkr: 0,
      totalPkr: 600,
      paymentMethod: "COD",
      status: "GRILLING",
      handledByStaffId: "OS-102",
      notes: "",
      dateKey: "2026-12-12",
      monthKey: "2026-12",
      createdAt: ts(-1900),
      updatedAt: ts(-1900),
    })
  );

  // 3. Staff & Owner can attach/update customer location link, manual address, mobile number & trigger rider alert
  await assertSucceeds(
    staffDb.collection("orders").doc("order_whatsapp_1").update({
      customerPhone: "0301-9998887",
      deliveryAddress: "Street 4, Model Town B, Hasilpur",
      locationLink: "https://maps.google.com/?q=29.6922,72.5457",
      orderChannel: "CALL",
      riderAlertRequested: true,
      riderAlertCount: 2,
      handledByStaffId: "OS-102",
      updatedAt: ts(-1500),
    })
  );
  await assertSucceeds(
    ownerDb.collection("orders").doc("order_whatsapp_1").update({
      locationLink: "https://maps.app.goo.gl/OwnerUpdatedPin99",
      deliveryAddress: "Near Canal Bridge, Hasilpur",
      updatedAt: ts(-1400),
    })
  );

  // 4. Staff CANNOT tamper with totalPkr when editing customer location/contact
  await assertFails(
    staffDb.collection("orders").doc("order_whatsapp_1").update({
      deliveryAddress: "Tampered",
      totalPkr: 100,
      updatedAt: ts(-1350),
    })
  );

  // 5. Staff broadcasts pickup notification to ALL available riders (audience: RIDER) and Rider reads it
  await assertSucceeds(
    staffDb.collection("notifications").doc("rider_pickup_bcast_1").set({
      targetUid: "ROLE_RIDER",
      audience: "RIDER",
      title: "PICKUP ALERT: OS-7701 (WHATSAPP)",
      message: "Bilal Ahmed (0301-9998887) · Rs. 4,950 COD · Location Link Attached",
      type: "RIDER_READY",
      read: false,
      createdByUid: STAFF_UID,
      createdAt: ts(-1300),
    })
  );
  await assertSucceeds(
    riderDb.collection("notifications").where("audience", "==", "RIDER").get()
  );

  // 6. Customer CANNOT broadcast fake rider alerts or edit order location
  await assertFails(
    custDb.collection("notifications").doc("cust_fake_rider_bcast").set({
      targetUid: "ROLE_RIDER",
      audience: "RIDER",
      title: "FAKE ALERT",
      message: "Spoofed",
      type: "RIDER_READY",
      read: false,
      createdByUid: CUSTOMER_UID,
      createdAt: ts(-1250),
    })
  );

  // 7. Rider can claim & start delivery on a riderAlertRequested order even while status is GRILLING
  await assertSucceeds(
    riderDb.collection("orders").doc("order_whatsapp_1").update({
      status: "OUT_FOR_DELIVERY",
      assignedRiderId: "RD-101",
      assignedRiderName: "Imran Rider",
      assignedRiderPhone: "0300-5554443",
      handledByStaffId: "RD-101",
      updatedAt: ts(-1100),
    })
  );

  // 8. Rider marks order DELIVERED -> Staff can no longer edit a finalized DELIVERED order
  await assertSucceeds(
    riderDb.collection("orders").doc("order_whatsapp_1").update({
      status: "DELIVERED",
      handledByStaffId: "RD-101",
      updatedAt: ts(-900),
    })
  );
  await assertFails(
    staffDb.collection("orders").doc("order_whatsapp_1").update({
      deliveryAddress: "Late Edit After Delivery",
      updatedAt: ts(-800),
    })
  );
});

test("Permanent Vendors with bank details, Daily Expenses & HD dish photos enforce Owner and Manager rules", async () => {
  await seedOwnerAndStaff();
  const MANAGER_UID = "manager_uid_99";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const t = ts(-9000);
    await db.collection("roleGrants").doc(MANAGER_UID).set({
      userId: MANAGER_UID,
      role: "MANAGER",
      staffDocId: "manager_1",
      staffId: "OS-010",
      credHash: OWNER_CRED_HASH,
      createdAt: t,
      updatedAt: t,
    });
  });
  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const managerDb = testEnv.authenticatedContext(MANAGER_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();
  const custDb = testEnv.authenticatedContext(CUSTOMER_UID).firestore();
  const now = ts(-3000);

  // 1. Owner creates a Permanent Vendor with full Bank & Wallet details
  await assertSucceeds(
    ownerDb.collection("vendors").doc("vendor_meats_1").set({
      vendorName: "Al-Madina Meat House",
      businessCategory: "INGREDIENTS",
      contactPerson: "Haji Tariq",
      phone: "0300-7711223",
      address: "Sabzi Mandi Road, Hasilpur",
      bankName: "Meezan Bank",
      accountTitle: "Al-Madina Meat Traders",
      accountNumber: "01020104556677",
      iban: "PK36MEZN0001020104556677",
      mobileWalletNumber: "0300-7711223",
      defaultPaymentMethod: "BANK_TRANSFER",
      notes: "Fresh morning mutton supply",
      active: true,
      createdByUid: OWNER_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // 2. Manager can read and update Permanent Vendor bank details, and create another Permanent Vendor
  await assertSucceeds(managerDb.collection("vendors").get());
  await assertSucceeds(
    managerDb.collection("vendors").doc("vendor_meats_1").update({
      mobileWalletNumber: "0301-8899001",
      defaultPaymentMethod: "RAAST",
      updatedAt: ts(-2500),
    })
  );
  await assertSucceeds(
    managerDb.collection("vendors").doc("vendor_coal_2").set({
      vendorName: "Hasilpur Oak Coal Depot",
      businessCategory: "CHARCOAL_FUEL",
      contactPerson: "Aslam Khan",
      phone: "0302-4455667",
      address: "Bypass Road, Hasilpur",
      bankName: "HBL",
      accountTitle: "Aslam Coal Traders",
      accountNumber: "998877665544",
      iban: "",
      mobileWalletNumber: "0302-4455667",
      defaultPaymentMethod: "EASYPAISA",
      notes: "Dry oak charcoal bags",
      active: true,
      createdByUid: MANAGER_UID,
      createdAt: ts(-2400),
      updatedAt: ts(-2400),
    })
  );

  // 3. Manager CANNOT delete Permanent Vendor; Owner CAN delete it
  await assertFails(managerDb.collection("vendors").doc("vendor_coal_2").delete());
  await assertSucceeds(ownerDb.collection("vendors").doc("vendor_coal_2").delete());

  // 4. Staff & Customer CANNOT read or create Permanent Vendors
  await assertFails(staffDb.collection("vendors").get());
  await assertFails(custDb.collection("vendors").get());
  await assertFails(
    staffDb.collection("vendors").doc("vendor_hack").set({
      vendorName: "Fake Vendor",
      businessCategory: "OTHER",
      defaultPaymentMethod: "CASH",
      active: true,
      createdByUid: STAFF_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // 5. Manager logs Daily Expense with full Vendor Details, Bank Info, Payment Method & Description
  await assertSucceeds(
    managerDb.collection("expenses").doc("exp_daily_vendor_1").set({
      title: "Fresh Mutton 15kg",
      category: "INGREDIENTS",
      amountPkr: 24500,
      dateKey: "2026-12-12",
      monthKey: "2026-12",
      vendorId: "vendor_meats_1",
      vendorName: "Al-Madina Meat House",
      vendorPhone: "0300-7711223",
      vendorAddress: "Sabzi Mandi Road, Hasilpur",
      vendorBankDetails: "Meezan Bank · Al-Madina Meat Traders · A/C: 01020104556677",
      invoiceNumber: "INV-2026-99",
      paymentMethod: "BANK_TRANSFER",
      paymentDescription: "Paid via Meezan Bank transfer for morning mutton bill",
      paymentReference: "MEZN-TXN-88412",
      paymentStatus: "CREDIT",
      notes: "Morning delivery verified",
      recordedByUid: MANAGER_UID,
      createdAt: ts(-2000),
      updatedAt: ts(-2000),
    })
  );

  // 6. Owner & Manager can read Daily Expenses and settle Credit invoice with payment method & ref
  await assertSucceeds(ownerDb.collection("expenses").get());
  await assertSucceeds(managerDb.collection("expenses").get());
  await assertSucceeds(
    managerDb.collection("expenses").doc("exp_daily_vendor_1").update({
      paymentStatus: "PAID",
      paymentMethod: "RAAST",
      paymentDescription: "Settled in full via Raast transfer",
      paymentReference: "RAAST-99102",
      updatedAt: ts(-1500),
    })
  );

  // 7. Invalid paymentMethod on expense is rejected
  await assertFails(
    ownerDb.collection("expenses").doc("exp_bad_method").set({
      title: "Bad Method Test",
      category: "OTHER",
      amountPkr: 1000,
      dateKey: "2026-12-12",
      monthKey: "2026-12",
      paymentMethod: "CRYPTO_INVALID",
      paymentStatus: "PAID",
      recordedByUid: OWNER_UID,
      createdAt: ts(-1200),
      updatedAt: ts(-1200),
    })
  );

  // 8. Regular Staff & Customer are strictly blocked from reading or logging Daily Expenses
  await assertFails(staffDb.collection("expenses").get());
  await assertFails(custDb.collection("expenses").get());

  // 9. HD Dish photoBase64 (up to 750,000 chars) succeeds; oversized (>750,000 chars) is rejected
  await assertSucceeds(
    ownerDb.collection("menuItems").doc("hd_dish_1").set({
      catalogType: "MENU",
      name: "HD Smoked Lamb Chops",
      category: "BBQ",
      description: "Charcoal-grilled lamb chops in HD showcase photo.",
      pricePkr: 2400,
      varietiesDetail: "Half||2400\nFull||4600",
      imageKey: "kebabs",
      photoBase64: "A".repeat(520000),
      dailySpecial: true,
      available: true,
      spiceLevel: "MEDIUM",
      prepMinutes: 25,
      createdAt: ts(-1100),
      updatedAt: ts(-1100),
    })
  );
  await assertFails(
    ownerDb.collection("menuItems").doc("hd_dish_too_big").set({
      catalogType: "MENU",
      name: "Too Huge Photo Dish",
      category: "BBQ",
      description: "Exceeds 750k limit.",
      pricePkr: 1200,
      imageKey: "kebabs",
      photoBase64: "A".repeat(760000),
      dailySpecial: false,
      available: true,
      spiceLevel: "MILD",
      prepMinutes: 15,
      createdAt: ts(-1000),
      updatedAt: ts(-1000),
    })
  );
});

test("End Day ownerWhatsAppNumber allows Owner updates, blocks Manager/Staff/Customer, and enforces 24-char cap", async () => {
  await seedOwnerAndStaff();
  const MANAGER_UID = "manager_uid_wa";
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const seedNow = ts(-5000);
    await db.collection("roleGrants").doc(MANAGER_UID).set({
      userId: MANAGER_UID,
      role: "MANAGER",
      staffDocId: "mgr_wa",
      staffId: "OS-019",
      credHash: "77889900112233445566aabbccddeeff77889900112233445566aabbccddeeff",
      createdAt: seedNow,
      updatedAt: seedNow,
    });
  });

  const ownerDb = testEnv.authenticatedContext(OWNER_UID).firestore();
  const mgrDb = testEnv.authenticatedContext(MANAGER_UID).firestore();
  const staffDb = testEnv.authenticatedContext(STAFF_UID).firestore();

  // Owner can save official End-of-Day WhatsApp number and public Restaurant mobile number
  await assertSucceeds(
    ownerDb.collection("restaurantConfig").doc("oak_and_smoke").update({
      restaurantPhoneNumber: "+923064621122",
      ownerWhatsAppNumber: "+923070666586",
      updatedAt: ts(-1000),
    })
  );

  // Oversized (>24 chars) WhatsApp or Restaurant numbers rejected
  await assertFails(
    ownerDb.collection("restaurantConfig").doc("oak_and_smoke").update({
      ownerWhatsAppNumber: "+9230012345678901234567890",
      updatedAt: ts(-800),
    })
  );
  await assertFails(
    ownerDb.collection("restaurantConfig").doc("oak_and_smoke").update({
      restaurantPhoneNumber: "+9230012345678901234567890",
      updatedAt: ts(-750),
    })
  );

  // Manager and Staff cannot overwrite Owner's private WhatsApp number or Restaurant public number
  await assertFails(
    mgrDb.collection("restaurantConfig").doc("oak_and_smoke").update({
      ownerWhatsAppNumber: "+923009999999",
      updatedAt: ts(-600),
    })
  );
  await assertFails(
    mgrDb.collection("restaurantConfig").doc("oak_and_smoke").update({
      restaurantPhoneNumber: "+923009999999",
      updatedAt: ts(-550),
    })
  );
  await assertFails(
    staffDb.collection("restaurantConfig").doc("oak_and_smoke").update({
      ownerWhatsAppNumber: "+923009999999",
      updatedAt: ts(-500),
    })
  );
  await assertFails(
    staffDb.collection("restaurantConfig").doc("oak_and_smoke").update({
      restaurantPhoneNumber: "+923009999999",
      updatedAt: ts(-450),
    })
  );
});








