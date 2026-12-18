import Anthropic from "@anthropic-ai/sdk";
import dotenv from "dotenv";
import express, { type NextFunction, type Request, type Response } from "express";
import multer from "multer";

dotenv.config();

const apiKey = process.env.ANTHROPIC_API_KEY;
if (!apiKey) {
  throw new Error("ANTHROPIC_API_KEY is required");
}
if (process.env.K_SERVICE && !process.env.BACKEND_API_KEY?.trim()) {
  throw new Error("BACKEND_API_KEY is required on Cloud Run");
}

const anthropic = new Anthropic({ apiKey });
const app = express();
const upload = multer({
  storage: multer.memoryStorage(),
  limits: { fileSize: 10 * 1024 * 1024, files: 1 },
  fileFilter: (_request, file, callback) => {
    if (["image/jpeg", "image/png", "image/webp"].includes(file.mimetype)) {
      callback(null, true);
      return;
    }
    callback(new Error("Only JPEG, PNG, and WebP images are supported"));
  },
});

app.get("/health", (_request, response) => {
  response.json({ ok: true });
});

app.post(
  "/analyze",
  authenticate,
  upload.single("image"),
  async (request, response) => {
    if (!request.file) {
      response.status(400).json({ error: "An image file is required" });
      return;
    }

    const image = request.file.buffer.toString("base64");
    const mediaType = request.file.mimetype as "image/jpeg" | "image/png" | "image/webp";
    const result = await anthropic.messages.create({
      model:
        process.env.ANTHROPIC_MODEL ?? "claude-sonnet-4-5-20250929",
      max_tokens: 1200,
      messages: [
        {
          role: "user",
          content: [
            {
              type: "image",
              source: {
                type: "base64",
                media_type: mediaType,
                data: image,
              },
            },
            {
              type: "text",
              text: [
                "Analyze the meal in this photo.",
                "List the likely foods, an estimated serving size, and estimated calories per item.",
                "Include a total calorie range and explain the assumptions.",
                "Call out uncertainty caused by hidden ingredients, portions, or unclear contents.",
                "State that the result is an estimate, not medical or nutritional advice.",
                "Keep the response concise and easy to read on a phone.",
              ].join(" "),
            },
          ],
        },
      ],
    });

    const analysis = result.content
      .filter((block) => block.type === "text")
      .map((block) => block.text)
      .join("\n")
      .trim();

    if (!analysis) {
      throw new Error("Claude returned no text analysis");
    }

    response.json({ analysis });
  },
);

app.use((error: unknown, _request: Request, response: Response, _next: NextFunction) => {
  console.error(error);
  if (error instanceof multer.MulterError) {
    response.status(400).json({ error: error.message });
    return;
  }
  if (error instanceof Error) {
    if (error.message.startsWith("Only JPEG")) {
      response.status(400).json({ error: error.message });
      return;
    }
    response.status(502).json({ error: "Image analysis failed" });
    return;
  }
  response.status(500).json({ error: "Unexpected server error" });
});

function authenticate(request: Request, response: Response, next: NextFunction) {
  const expectedKey = process.env.BACKEND_API_KEY;
  if (!expectedKey) {
    next();
    return;
  }

  if (request.header("Authorization") !== `Bearer ${expectedKey}`) {
    response.status(401).json({ error: "Unauthorized" });
    return;
  }
  next();
}

const port = Number(process.env.PORT ?? "8787");
app.listen(port, "0.0.0.0", () => {
  console.log(`AI calorie backend listening on http://0.0.0.0:${port}`);
});

