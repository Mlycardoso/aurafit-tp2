// Catalogo de demonstracao: cadastra categorias, marcas e wheys pela API (admin), sem SQL e sem migration.
// Uso (na raiz do projeto): node deploy/seed-demo/seed-demo.mjs [URL da API, padrao http://localhost/api] [--trocar-fotos]
// A senha do admin vem do .env (AURAFIT_ADMIN_EMAIL / AURAFIT_ADMIN_PASSWORD) e nunca e impressa.
// Pode rodar de novo: categorias e marcas sao achadas pelo nome e produtos pelo SKU (atualiza, nao duplica).
// Fotos opcionais em deploy/seed-demo/imagens/<GTIN>.png ou .jpg (pasta fora do Git); so envia se o produto nao tem foto,
// ou sempre, com --trocar-fotos.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const AQUI = path.dirname(fileURLToPath(import.meta.url));
const RAIZ = path.resolve(AQUI, '..', '..');
const TROCAR_FOTOS = process.argv.includes('--trocar-fotos');
const API = process.argv.slice(2).find((a) => !a.startsWith('--')) || 'http://localhost/api';
const dados = JSON.parse(fs.readFileSync(path.join(AQUI, 'produtos.json'), 'utf8'));

const env = fs.existsSync(path.join(RAIZ, '.env')) ? fs.readFileSync(path.join(RAIZ, '.env'), 'utf8') : '';
const doEnv = (k) => process.env[k] || (env.match(new RegExp(`^${k}=(.*)$`, 'm')) ?? [])[1]?.trim().replace(/^["']|["']$/g, '');
const email = doEnv('AURAFIT_ADMIN_EMAIL') || 'admin@aurafit.local';
const senha = doEnv('AURAFIT_ADMIN_PASSWORD');
if (!senha) { console.error('Defina AURAFIT_ADMIN_PASSWORD no .env.'); process.exit(1); }

let token = '';
async function api(metodo, rota, corpo) {
  const r = await fetch(API + rota, { method: metodo, headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}) },
    body: corpo === undefined ? undefined : JSON.stringify(corpo) });
  const texto = await r.text();
  const json = texto ? JSON.parse(texto) : {};
  if (!r.ok) throw new Error(`${metodo} ${rota}: ${r.status} ${json.detail ?? json.title ?? ''} ${JSON.stringify(json.violations ?? json.errors ?? '')}`.slice(0, 400));
  return json;
}
const todos = async (rota) => { const r = await api("GET", `${rota}?page=0&pageSize=100`); return Array.isArray(r) ? r : (r.items ?? []); };
const chave = (s) => s.normalize('NFD').replace(/[̀-ͯ]/g, '').trim().toLowerCase();

token = (await api('POST', '/auth/login', { email, senha })).accessToken;

// Categorias
const categorias = new Map((await todos('/categorias')).map((c) => [chave(c.nome), c]));
for (const c of dados.categorias) {
  if (!categorias.has(chave(c.nome))) categorias.set(chave(c.nome), await api('POST', '/categorias', { ...c, ativo: true }));
}

// Marcas, ligadas as categorias em que tem produtos
const marcas = new Map((await todos('/marcas')).map((m) => [chave(m.nome), m]));
const catsDaMarca = new Map();
for (const p of dados.produtos) {
  const ids = catsDaMarca.get(p.marca) ?? new Set();
  ids.add(categorias.get(chave(p.categoria)).id);
  catsDaMarca.set(p.marca, ids);
}
for (const [nome, ids] of catsDaMarca) {
  const existente = marcas.get(chave(nome));
  const corpo = { nome, descricao: existente?.descricao ?? null, ativo: true,
    idsCategorias: [...new Set([...(existente?.categorias ?? []).map((c) => c.id).filter(Boolean), ...ids])] };
  marcas.set(chave(nome), existente ? await api('PUT', `/marcas/${existente.id}`, corpo) : await api('POST', '/marcas', corpo));
}

// Produtos (pelo SKU)
const porSku = new Map((await todos('/produtos')).filter((p) => p.sku).map((p) => [p.sku, p]));
let criados = 0, atualizados = 0, fotos = 0;
for (const p of dados.produtos) {
  const corpo = {
    nome: `${p.nome} ${p.sabor}`,
    descricao: `${p.categoria} ${p.marca}, sabor ${p.sabor.toLowerCase()}, ${p.pesoGramas} g. Tabela nutricional do rótulo.`,
    preco: p.preco, estoque: p.estoque, ativo: true,
    idCategoria: categorias.get(chave(p.categoria)).id, idMarca: marcas.get(chave(p.marca)).id, idsFornecedores: [],
    sku: p.sku, sabor: p.sabor, pesoGramas: p.pesoGramas, gtin: p.gtin, nutricao: { ...p.nutricao, fonte: "OPEN_FOOD_FACTS", importadoEm: `${dados.consultadoEm}T12:00:00` },
    zeroLactose: p.zeroLactose ?? null, vegano: false, semAcucar: null, ingredientes: null, alergenos: p.alergenos ?? null,
  };
  const atual = porSku.get(p.sku) ?? (p.skuAnterior ? porSku.get(p.skuAnterior) : undefined);
  // No update, preserva o estoque atual (pode ter mudado com pedidos).
  const salvo = atual ? await api('PUT', `/produtos/${atual.id}`, { ...corpo, estoque: atual.estoque, idsFornecedores: (atual.fornecedores ?? []).map((f) => f.id) })
                      : await api('POST', '/produtos', corpo);
  atual ? atualizados++ : criados++;
  // Prefere a foto padronizada (.png, 800x800 sem fundo); --trocar-fotos substitui a foto atual.
  const foto = ['png', 'jpg'].map((ext) => path.join(AQUI, 'imagens', `${p.gtin}.${ext}`)).find((f) => fs.existsSync(f));
  if (foto && (!salvo.imagemUrl || TROCAR_FOTOS)) {
    const png = foto.endsWith('.png');
    const form = new FormData();
    form.append('arquivo', new Blob([fs.readFileSync(foto)], { type: png ? 'image/png' : 'image/jpeg' }), path.basename(foto));
    const r = await fetch(`${API}/produtos/${salvo.id}/imagem`, { method: 'POST', headers: { Authorization: `Bearer ${token}` }, body: form });
    if (r.ok) fotos++; else console.warn(`foto de ${p.sku}: ${r.status}`);
  }
}
// Itens trocados em versoes anteriores do catalogo: inativa (preserva pedidos e historico).
let inativados = 0;
for (const sku of dados.skusRemovidos ?? []) {
  const antigo = porSku.get(sku);
  if (antigo?.ativo) { await api('PATCH', `/produtos/${antigo.id}/inativar`); inativados++; }
}
console.log(`Inativados: ${inativados}.`);
console.log(`Catalogo de demonstracao: ${criados} criados, ${atualizados} atualizados, ${fotos} fotos enviadas.`);
