import express from "express";
import cors from "cors";
import dotenv from "dotenv";
import OpenAI from "openai";

dotenv.config();
const app = express();
app.use(cors());
app.use(express.json({ limit: "12mb" }));

app.get("/health", (_req, res) => res.json({ ok: true, service: "CPNS AI API" }));

app.post("/api/solve", async (req, res) => {
  try {
    const { category = "SKD", questionText } = req.body ?? {};
    if (!questionText || typeof questionText !== "string") {
      return res.status(400).json({ error: "questionText wajib diisi." });
    }
    if (!process.env.OPENAI_API_KEY) {
      return res.status(503).json({ error: "OPENAI_API_KEY belum dikonfigurasi di server." });
    }
    const ai = new OpenAI({ apiKey: process.env.OPENAI_API_KEY });
    const completion = await ai.chat.completions.create({
      model: process.env.OPENAI_MODEL || "gpt-4o-mini",
      temperature: 0.2,
      messages: [
        { role: "system", content: "Anda adalah tutor persiapan CPNS Indonesia. Analisis soal secara teliti. Untuk TWK jelaskan konsep kebangsaan/konstitusi; TIU tampilkan langkah hitung/logika; TKP nilai setiap opsi berdasarkan orientasi pelayanan, profesionalisme, integritas, jejaring kerja, sosial budaya, TIK, dan anti-radikalisme lalu jelaskan opsi terbaik; SKB sesuaikan bidang yang disebut. Jangan mengarang fakta atau regulasi. Jika soal tidak lengkap, nyatakan asumsi atau minta bagian yang hilang. Berikan format: Kategori, Jawaban paling tepat, Pembahasan, Mengapa opsi lain kurang tepat (jika pilihan tersedia), Tips cepat." },
        { role: "user", content: `Kategori: ${category}\nSoal:\n${questionText}` }
      ]
    });
    res.json({ answer: completion.choices[0]?.message?.content ?? "Jawaban tidak tersedia." });
  } catch (error) {
    console.error(error);
    res.status(500).json({ error: "Gagal memproses soal AI." });
  }
});

const port = Number(process.env.PORT || 3000);
app.listen(port, "0.0.0.0", () => console.log(`CPNS AI API listening on ${port}`));
