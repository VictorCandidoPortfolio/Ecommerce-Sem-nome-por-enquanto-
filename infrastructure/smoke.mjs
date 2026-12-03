import assert from 'node:assert/strict';
import { randomUUID, randomInt } from 'node:crypto';

const base = process.env.API_URL ?? 'http://localhost:8082';
const tag = randomUUID().slice(0,8);
const adminEmail = process.env.DEMO_ADMIN_EMAIL ?? 'gestao@virarua.test';
const adminPassword = process.env.DEMO_ADMIN_PASSWORD ?? 'ViraRua!2026';

async function request(method,path,{ token,body,expected=200 }={}) {
  const headers = { ...(token ? { Authorization:'Bearer '+token } : {}), ...(body ? { 'Content-Type':'application/json' } : {}) };
  const response = await fetch(base+path,{ method,headers,body:body ? JSON.stringify(body) : undefined,signal:AbortSignal.timeout(15_000) });
  const raw = await response.text();
  assert.equal(response.status,expected,method+' '+path+' → '+raw);
  if (!raw) return undefined;
  return response.headers.get('content-type')?.includes('json') ? JSON.parse(raw) : raw;
}

const endpoints = (token) => ({
  get: (path,expected) => request('GET','/api'+path,{token,expected}),
  post: (path,body,expected) => request('POST','/api'+path,{token,body,expected}),
  put: (path,body,expected) => request('PUT','/api'+path,{token,body,expected})
});

function demoCpf() {
  const digits = [...String(randomInt(100000000,999999999))].map(Number);
  for (const index of [9,10]) {
    digits.push(digits.reduce((sum,digit,i)=>sum+digit*(index+1-i),0)*10%11%10);
  }
  return digits.join('');
}

const addr = { cep:'01001-000',logradouro:'Praça da Sé',numero:'1',complemento:'',bairro:'Sé',cidade:'São Paulo',uf:'SP',destinatario:'Cliente de teste' };
const anonymous = endpoints();
await request('GET','/actuator/health');
const publicCatalog = await anonymous.get('/catalogo/produtos');
const publicProduct = publicCatalog.find(p=>p.slug==='camiseta-asfalto');
assert.ok(publicProduct);
assert.ok(!('fornecedorId' in publicProduct));
assert.ok(publicProduct.variacoes.every(variant=>!('custo' in variant) && !('fisico' in variant)));
assert.ok(!('fornecedores' in await anonymous.get('/catalogo/filtros')));
await anonymous.get('/gestao/pedidos',401);
await anonymous.post('/gestao/imagens',{imagemBase64:'https://example.test/foto.png'},401);
await anonymous.post('/auth/gestao',{email:adminEmail,senha:randomUUID()},401);
const staffSession = await anonymous.post('/auth/gestao',{email:adminEmail,senha:adminPassword});
assert.match(staffSession.token,/^[\w-]+\.[\w-]+\.[\w-]+$/);
assert.ok(staffSession.usuario.permissoes.includes('GESTAO'));
const [header, payload, signature] = staffSession.token.split('.');
const altered = (signature[0] === 'A' ? 'B' : 'A') + signature.slice(1);
await endpoints([header,payload,altered].join('.')).get('/auth/eu',401);
await endpoints('A'.repeat(43)).get('/auth/eu',401);
await endpoints('sessao-antiga').get('/catalogo/produtos');
const staff = endpoints(staffSession.token);
assert.deepEqual(await staff.get('/auth/eu'),staffSession.usuario);
await staff.post('/gestao/imagens',{imagemBase64:'https://example.test/foto.png'},400);
const initialRegister = await staff.get('/gestao/caixa');
assert.ok(!initialRegister.aberto,'Feche a sessão de caixa de teste antes de iniciar.');

const category = { nome:'Categoria '+tag, slug:'categoria-'+tag, paiId:null };
const categoryPhoto = 'https://res.cloudinary.com/test-cloud/image/upload/v1/categoria.png';
const {id:categoryId} = await staff.post('/gestao/categorias',{...category,imagem:categoryPhoto},201);
const {id:childId} = await staff.post('/gestao/categorias',{nome:'Filha '+tag,slug:'filha-'+tag,paiId:categoryId},201);
await staff.put('/gestao/categorias/'+categoryId,{...category,paiId:childId},400);
await staff.put('/gestao/categorias/'+categoryId,{...category,paiId:categoryId},400);
await staff.put('/gestao/categorias/'+categoryId,{...category,nome:'Categoria editada '+tag});
const categories = await staff.get('/gestao/categorias');
assert.equal(categories.find(row=>row.id===categoryId).nome,'Categoria editada '+tag);
assert.equal(categories.find(row=>row.id===categoryId).imagem,categoryPhoto);
assert.equal(categories.find(row=>row.id===childId).paiId,categoryId);
const publicCategory = async () => (await anonymous.get('/catalogo/filtros')).categorias.find(row=>row.id===categoryId);
assert.equal((await publicCategory()).imagem,categoryPhoto);
await staff.put('/gestao/categorias/'+categoryId,{...category,imagem:'data:image/png;base64,AAAA'},400);
await staff.put('/gestao/categorias/'+categoryId,{...category,imagem:'/media/camiseta.jpg'});
assert.equal((await publicCategory()).imagem,'/media/camiseta.jpg');
await staff.put('/gestao/categorias/'+categoryId,{...category,removerImagem:true});
assert.equal((await publicCategory()).imagem,undefined);

const {id:supplierId} = await staff.post('/gestao/fornecedores',{nome:'Fornecedor '+tag,email:null},201);
await staff.put('/gestao/fornecedores/'+supplierId,{nome:'Fornecedor editado '+tag,email:tag+'@example.test'});
assert.deepEqual((await staff.get('/gestao/fornecedores')).find(row=>row.id===supplierId),
  {id:supplierId,nome:'Fornecedor editado '+tag,email:tag+'@example.test'});

await staff.post('/gestao/categorias',category,409);

const spec = { nome:'Produto de teste '+tag,slug:'teste-'+tag,descricao:'Item temporário cadastrado na verificação',marcaId:1,fornecedorId:supplierId,
  precoBase:89.90,ativo:false,destaque:false,categorias:[categoryId],colecoes:[1],imagens:['/media/camiseta.jpg'] };
const {id:product} = await staff.post('/gestao/produtos',spec,201);
const variation = {sku:'TESTE-'+tag,codigoBarras:null,preco:null,ativo:true,valores:[1],limiteBaixo:1};
const {id:variant} = await staff.post('/gestao/produtos/'+product+'/variacoes',variation,201);
await staff.put('/gestao/produtos/'+product+'/variacoes/'+variant,{...variation,valores:[2]});
const enable = {...spec,ativo:true};
await staff.put('/gestao/produtos/'+product,enable);
await staff.post('/gestao/estoque/'+variant,{quantidade:2,motivo:'Carga do cenário de teste',custoEntrada:30},204);

async function customer(suffix) {
  const email=tag+'-'+suffix+'@example.test';
  const senha='AcessoDemo-42';
  const session=await anonymous.post('/auth/cadastro',{ nome:'Cliente de teste '+suffix,email,
    telefone:'11999990000',senha },201);
  assert.ok(!('senha' in session.usuario) && !('senha_hash' in session.usuario));
  return { api:endpoints(session.token),usuario:session.usuario,email,senha,cpf:demoCpf() };
}

async function cart(client,quantity,confirmarPrecos=false) {
  return client.api.put('/carrinho',{itens:[{variacaoId:variant,quantidade:quantity}],confirmarPrecos});
}

async function quote(client,cupom=null,endereco=addr,expected=200) {
  return client.api.post('/checkout/cotacao',{endereco,cupom},expected);
}

function checkout(client,price,cupom=null,chave=randomUUID(),expected=201) {
  return client.api.post('/checkout',{endereco:addr,cupom,cpf:client.cpf,metodo:'PIX',total:price.total,chave},expected);
}

function resolve(client,order,resultado) {
  return client.api.post('/pedidos/'+order.id+'/pagamento-demo',{resultado});
}

async function stock() {
  return (await staff.get('/gestao/estoque')).find(p=>p.id===product).variacoes.find(v=>v.id===variant);
}

const first=await customer('principal');
const secondSession=await anonymous.post('/auth/login',{email:first.email.toUpperCase(),senha:first.senha});
assert.deepEqual(secondSession.usuario,first.usuario);
assert.notEqual((await first.api.get('/auth/eu')).clienteId,undefined);
await anonymous.post('/auth/gestao',{email:first.email,senha:first.senha},403);
const secondLogin=endpoints(secondSession.token);
await secondLogin.post('/auth/sair',undefined,204);
await secondLogin.get('/auth/eu',401);
assert.deepEqual(await first.api.get('/auth/eu'),first.usuario);
await first.api.get('/gestao/pedidos',403);
await first.api.get('/gestao/categorias',403);
await first.api.get('/gestao/fornecedores',403);
await first.api.post('/gestao/imagens',{imagemBase64:'https://example.test/foto.png'},403);
const merged = await first.api.post('/carrinho/mesclar',{itens:[{variacaoId:variant,quantidade:4,precoVisto:89.90}]});
assert.equal(merged[0].quantidade,2);
assert.equal(merged[0].imagem,spec.imagens[0]);
const selected = (await staff.get('/gestao/referencias')).atributos.find(value=>value.id===2);
assert.deepEqual(merged[0].atributos,[{nome:selected.nome,valor:selected.valor}]);
await quote(first,null,{...addr,cep:'20000-000'},400);
await staff.put('/gestao/produtos/'+product,{...enable,precoBase:99.90});
await quote(first,null,addr,409);
await cart(first,2,true);
const coupon='VIRARUA10';
const price=await quote(first,coupon);
assert.equal(price.total,194.72);
assert.equal(price.desconto,19.98);
const attempt=await checkout(first,price,coupon);
assert.equal((await stock()).reservado,2);
assert.equal((await resolve(first,attempt,'RECUSAR')).status,'CANCELADO');
assert.equal((await stock()).reservado,0);
assert.equal((await first.api.get('/carrinho'))[0].quantidade,2);
const checkoutKey=randomUUID();
const paid=await checkout(first,price,coupon,checkoutKey);
assert.equal((await checkout(first,price,coupon,checkoutKey)).id,paid.id);
const detail=await staff.get('/gestao/pedidos/'+paid.id);
assert.equal(JSON.parse(detail.endereco).cep,addr.cep);
assert.equal((await resolve(first,paid,'APROVAR')).status,'AGUARDANDO_ACEITE');
assert.equal((await resolve(first,paid,'APROVAR')).historico.length,2);
assert.equal((await first.api.get('/carrinho')).length,0);
assert.equal((await stock()).fisico,2);

await staff.post('/gestao/caixa/abrir',{saldoInicial:50});
const sale = { itens:[{variacaoId:variant,quantidade:1}],pagamentos:[{metodo:'DINHEIRO',valor:100}],desconto:0,chave:randomUUID() };
await staff.post('/gestao/pdv/vendas',sale,409);
for (const next of ['ACEITO','EM_PREPARO','A_CAMINHO','ENTREGUE']) {
  const order=await staff.post('/gestao/pedidos/'+paid.id+'/status',{status:next,rastreio:next==='A_CAMINHO'?'ROTA-TESTE':null});
  assert.equal(order.status,next);
}
assert.equal((await stock()).fisico,0);
const toReturn=await first.api.post('/pedidos/'+paid.id+'/pos-venda',
  {tipo:'DEVOLUCAO',motivo:'Teste de devolução parcial',itemId:paid.itens[0].id,quantidade:1},201);
await staff.post('/gestao/pos-venda/'+toReturn.id,{acao:'APROVAR',motivo:null,unidadesVendaveis:null},204);
assert.equal((await stock()).fisico,0);
await staff.post('/gestao/pos-venda/'+toReturn.id,{acao:'CONFERIR',motivo:null,unidadesVendaveis:1},204);
assert.equal((await stock()).fisico,1);
const inspected=(await first.api.get('/pos-venda')).find(r=>r.id===toReturn.id);
assert.equal(inspected.reembolso,89.91);

const [a,b]=await Promise.all([customer('disputa-a'),customer('disputa-b')]);
await Promise.all([cart(a,1),cart(b,1)]);
const [priceA,priceB]=await Promise.all([quote(a),quote(b)]);
const attemptConcurrent=(client,quoted)=>checkout(client,quoted).then(order=>({client,order})).catch(error=>{
  assert.equal(error.actual,409);
  return null;
});
const outcomes=await Promise.all([attemptConcurrent(a,priceA),attemptConcurrent(b,priceB)]);
const winners=outcomes.filter(Boolean);
assert.equal(winners.length,1);
assert.equal((await stock()).reservado,1);
await resolve(winners[0].client,winners[0].order,'CANCELAR');
const sold=await staff.post('/gestao/pdv/vendas',sale,201);
assert.equal(sold.total,99.90);
assert.equal(sold.troco,0.10);
assert.equal((await staff.post('/gestao/pdv/vendas',sale,201)).id,sold.id);
assert.equal((await stock()).disponivel,0);

const close={dinheiro:150,pix:0,credito:0,debito:0,motivo:null};
await staff.post('/gestao/caixa/fechar',close,400);
const closed=await staff.post('/gestao/caixa/fechar',{...close,motivo:'Diferença do cenário de teste'});
assert.equal(closed.aberto,false);
assert.equal(closed.conferencia.find(r=>r.metodo==='DINHEIRO').divergencia,0.10);
assert.match(await staff.get('/gestao/vendas.csv'),new RegExp(sold.numero));
assert.ok((await staff.get('/gestao/dashboard')).periodo.pedidos>=2);
assert.ok((await staff.get('/gestao/auditoria')).length>0);
const [notice]=await first.api.get('/notificacoes');
assert.ok(notice);
await first.api.post('/notificacoes/'+notice.id+'/ler',undefined,204);
assert.ok((await first.api.get('/notificacoes')).find(item=>item.id===notice.id).lidaEm);

await staff.put('/gestao/produtos/'+product,{...enable,ativo:false,precoBase:99.90});
console.log('Fluxos verificados: cadastro, login, JWT, logout, autorização, carrinho, preço, frete, cupom, reserva concorrente, pagamento idempotente, entrega, devolução, PDV, caixa e CSV.');
