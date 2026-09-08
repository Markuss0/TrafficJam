import { createServer, type Server } from "node:http";

const jsonHeaders = {
  "content-type": "application/json; charset=utf-8"
};

export function createApp(): Server {
  return createServer((request, response) => {
    if (request.method === "GET" && request.url === "/health") {
      response.writeHead(200, jsonHeaders);
      response.end(JSON.stringify({ status: "ok" }));
      return;
    }

    response.writeHead(404, jsonHeaders);
    response.end(JSON.stringify({ error: "Not found" }));
  });
}
