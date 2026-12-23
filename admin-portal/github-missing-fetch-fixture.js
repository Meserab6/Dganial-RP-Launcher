const nativeFetch = globalThis.fetch;
let storedContent = null;
const fileSha = "fresh-store-fixture-sha";
globalThis.fetch = async (input, init = {}) => {
  const url = typeof input === "string" ? input : input?.url || String(input);
  if (url.startsWith("https://api.github.com/repos/")) {
    if ((init.method || "GET").toUpperCase() === "PUT") {
      const body = JSON.parse(init.body || "{}");
      storedContent = body.content;
      return new Response(JSON.stringify({ content: { sha: fileSha } }), {
        status: 201,
        headers: { "Content-Type": "application/json" },
      });
    }
    if (!storedContent) {
      return new Response(JSON.stringify({ message: "Not Found" }), {
        status: 404,
        headers: { "Content-Type": "application/json" },
      });
    }
    return new Response(JSON.stringify({
      type: "file",
      sha: fileSha,
      content: storedContent,
    }), {
      status: 200,
      headers: { "Content-Type": "application/json" },
    });
  }
  return nativeFetch(input, init);
};
