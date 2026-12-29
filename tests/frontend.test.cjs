const { test } = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const vm = require("node:vm");

const root = path.join(__dirname, "../src/main/resources/static");
const source = name => fs.readFileSync(path.join(root, "js", name), "utf8");
function storage(initial = {}) {
  const entries = new Map(Object.entries(initial));
  return { getItem: key => entries.get(key) ?? null, setItem: (key, value) => entries.set(key, String(value)),
    removeItem: key => entries.delete(key) };
}
function harness() {
  const elements = new Map();
  const element = id => {
    if (!elements.has(id)) elements.set(id, { innerHTML: "", textContent: "", disabled: false,
      style: {}, className: "", listeners: {}, addEventListener(name, fn) { this.listeners[name] = fn; },
      querySelectorAll() { return []; } });
    return elements.get(id);
  };
  const context = vm.createContext({ console, Date, Promise, Map, Array, Number, String,
    URLSearchParams, AbortSignal, setInterval: () => 1, clearInterval() {},
    document: { getElementById: element, addEventListener() {} },
    window: { location: { search: "?examId=1", href: "", pathname: "/pages/exam.html" } },
    sessionStorage: storage({ token: "test-session", role: "ROLE_STUDENT" }),
    localStorage: storage({ token: "legacy-token", unrelated: "keep" }) });
  vm.runInContext(source("api.js"), context);
  return { context, element, run: script => vm.runInContext(script, context) };
}
const ready = () => new Promise(resolve => setImmediate(resolve));
const exam = () => ({ attemptId: 1, examTitle: "Exam", deadline: new Date(Date.now() + 600000).toISOString(),
  serverTime: new Date().toISOString(), completed: false, accessToken: "renewed-test-session", savedAnswers: { 1: "A" },
  questions: [{ id: 1, questionText: "Literal <b>text</b>", marks: 5,
    options: [{ id: 1, optionLabel: "A", optionText: "<img src=x>" }, { id: 2, optionLabel: "B", optionText: "Beta" }] }] });

test("API is same-origin and removes only legacy authentication keys", () => {
  const h = harness();
  assert.equal(h.run("API_BASE"), "/api");
  assert.equal(h.context.localStorage.getItem("token"), null);
  assert.equal(h.context.localStorage.getItem("unrelated"), "keep");
  assert.equal(h.run("getToken()"), "test-session");
  h.run("clearAuth()");
  assert.equal(h.run("getToken()"), null);
});

test("text is escaped in HTML and attributes", () => {
  const h = harness();
  assert.equal(h.run('escapeHtml(\'<b title="x">&\\\'</b>\')'), "&lt;b title=&quot;x&quot;&gt;&amp;&#39;&lt;/b&gt;");
});

test("bad login shows the actual error rather than logging out a session", async () => {
  const h = harness();
  h.context.fetch = async () => ({ status: 401, ok: false, json: async () => ({ message: "Invalid email or password" }) });
  await assert.rejects(h.run('apiFetch("/auth/login", {method:"POST"})'), /Invalid email or password/);
  assert.equal(h.context.window.location.href, "");
});

test("expired protected session is cleared", async () => {
  const h = harness();
  h.context.fetch = async () => ({ status: 401, ok: false, json: async () => ({}) });
  await assert.rejects(h.run('apiFetch("/student/results")'), /Session expired/);
  assert.equal(h.run("getToken()"), null);
  assert.equal(h.context.window.location.href, "/pages/login.html");
});

test("exam renews session, restores answers, escapes content, and waits for saves before submission", async () => {
  const h = harness();
  const calls = [];
  let release;
  h.context.apiFetch = async route => {
    if (route.endsWith("/start")) return { data: exam() };
    if (route.endsWith("/answers")) {
      calls.push("save-start");
      await new Promise(resolve => { release = resolve; });
      calls.push("save-end");
      return {};
    }
    if (route.endsWith("/submit")) { calls.push("submit"); return {}; }
    throw new Error("Unexpected route");
  };
  vm.runInContext(source("exam.js"), h.context);
  await ready();
  assert.equal(h.context.sessionStorage.getItem("token"), "renewed-test-session");
  const html = h.element("questionsContainer").innerHTML;
  assert.ok(html.includes("&lt;b&gt;text&lt;/b&gt;"));
  assert.ok(html.includes("&lt;img src=x&gt;"));
  assert.ok(html.includes("checked"));
  h.element("questionsContainer").listeners.change({ target: {
    matches: () => true, dataset: { questionId: "1" }, value: "A"
  } });
  await ready();
  const submission = h.run("submitExam()");
  await ready();
  assert.deepEqual(calls, ["save-start"]);
  release();
  await submission;
  assert.deepEqual(calls, ["save-start", "save-end", "submit"]);
  assert.equal(h.context.window.location.href, "result.html");
});

test("unsaved answers stop manual submission and can be retried", async () => {
  const h = harness();
  let submits = 0;
  let offline = true;
  h.context.apiFetch = async route => {
    if (route.endsWith("/start")) return { data: exam() };
    if (route.endsWith("/answers")) { if (offline) throw new Error("Offline"); return {}; }
    if (route.endsWith("/submit")) { submits++; return {}; }
  };
  vm.runInContext(source("exam.js"), h.context);
  await ready();
  h.element("questionsContainer").listeners.change({ target: {
    matches: () => true, dataset: { questionId: "1" }, value: "B"
  } });
  await ready();
  await h.run("submitExam()");
  assert.equal(submits, 0);
  assert.equal(h.element("submitBtn").disabled, false);
  offline = false;
  await h.run("submitExam()");
  assert.equal(submits, 1);
});

test("completed attempt goes directly to results", async () => {
  const h = harness();
  h.context.apiFetch = async () => ({ data: { ...exam(), completed: true } });
  vm.runInContext(source("exam.js"), h.context);
  await ready();
  assert.equal(h.context.window.location.href, "result.html");
});

test("every page uses existing external scripts and no inline JavaScript", () => {
  const pages = [path.join(root, "index.html"), ...fs.readdirSync(path.join(root, "pages"))
    .filter(name => name.endsWith(".html")).map(name => path.join(root, "pages", name))];
  for (const file of pages) {
    const html = fs.readFileSync(file, "utf8");
    assert.doesNotMatch(html, /<script\s*>|\bon(?:click|change|submit)\s*=/i, file);
    for (const match of html.matchAll(/<script src="([^"]+)"/g)) {
      const target = match[1].startsWith("/") ? path.join(root, match[1]) : path.resolve(path.dirname(file), match[1]);
      assert.ok(fs.existsSync(target), target);
      new vm.Script(fs.readFileSync(target, "utf8"), { filename: target });
    }
  }
});
