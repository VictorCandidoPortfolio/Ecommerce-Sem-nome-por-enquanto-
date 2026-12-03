import { afterNextRender, Component, computed, ElementRef, inject, Injector, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { AfterSale, Api, Banner, CartQuantity, currency, message, Order, Product, References, searchKey, Session, status, User, Variant } from '../../shared/api';

type Tab = 'dashboard'|'pedidos'|'catalogo'|'categorias'|'fornecedores'|'estoque'|'pdv'|'caixa'|'pos-venda'|'conteudo'|'auditoria';
type ProductPanel = 'information' | 'variants';
type CatalogEditor = { kind: 'category' | 'supplier' | 'variant'; id: number | null };
type Category = { id: number; nome: string; slug: string; paiId?: number; ativo: boolean; imagem?: string };
type Supplier = { id: number; nome: string; email?: string };
type Method = 'DINHEIRO'|'PIX'|'CREDITO'|'DEBITO';
type ImageDraft = { src: string; name: string; file?: File };
type ProductForm = { nome:string; slug:string; descricao:string; marcaId:number|null; fornecedorId:number|null; precoBase:number|null;
  ativo:boolean; destaque:boolean; categorias:number[]; colecoes:number[]; imagens:ImageDraft[] };
type VariantForm = { sku:string; codigoBarras:string; preco:number|null; ativo:boolean; valores:Record<number,number|null>; limiteBaixo:number };
type StockLog = { tipo:string; fisico:number; reservado:number; motivo:string; criadoEm:string; responsavel?:string };
type Audit = { id:number; acao:string; entidade:string; entidadeId:number; motivo?:string; ocorridoEm:string; nome?:string };
type RegisterSession = {
  aberto:boolean; nome?:string; saldoInicial?:number; esperado?:Record<Method,number>;
  movimentos?:{ tipo:string; metodo:Method; valor:number; motivo?:string }[];
  conferencia?:{ metodo:Method; esperado:number; informado:number; divergencia:number; justificativa?:string }[];
};
type Metrics = { pedidos:number; bruto:number; descontos:number; frete:number; pago:number; reembolsos:number; custoConhecido:number; unidadesSemCusto:number };
type Dashboard = {
  hoje:Metrics; periodo:Metrics; canais:{canal:string;pedidos:number;valor:number}[]; aguardandoAceite:number;
  destaques:{nome:string;unidades:number}[]; baixoEstoque:{nome:string;sku:string;disponivel:number}[];
};
type StockRow = { product:Product; variant:Variant };
const METHODS: Method[] = ['DINHEIRO','PIX','CREDITO','DEBITO'];
const IMAGE_TYPES = ['image/jpeg', 'image/png', 'image/webp'];
const MAX_IMAGE_BYTES = 5 * 1024 * 1024;
const MAX_PRODUCT_IMAGES = 12;
const cleanProduct = ():ProductForm => ({nome:'',slug:'',descricao:'',marcaId:1,fornecedorId:null,precoBase:null,ativo:false,destaque:false,categorias:[],colecoes:[],imagens:[]});
const cleanVariant = ():VariantForm => ({sku:'',codigoBarras:'',preco:null,ativo:true,valores:{},limiteBaixo:3});
const emptyPayments = ():Record<Method,number> => ({DINHEIRO:0,PIX:0,CREDITO:0,DEBITO:0});

class ImageReadError extends Error {}

@Component({selector:'vr-admin',imports:[FormsModule],templateUrl:'./admin.html'})
export class Admin {
  private readonly api = inject(Api);
  private readonly injector = inject(Injector);
  private readonly catalogDialog = viewChild<ElementRef<HTMLDialogElement>>('catalogDialog');
  readonly user = signal<User|null>(null);
  readonly tab = signal<Tab>('dashboard');
  readonly busy = signal(false);
  readonly uploadStatus = signal('');
  readonly error = signal('');
  readonly success = signal('');
  readonly online = signal(navigator.onLine);
  readonly dashboard = signal<Dashboard|null>(null);
  readonly products = signal<Product[]>([]);
  readonly posProducts = signal<Product[]>([]);
  readonly refs = signal<References>({ categorias:[],marcas:[],colecoes:[],atributos:[] });
  readonly orders = signal<Order[]>([]);
  readonly order = signal<Order|null>(null);
  readonly afterSales = signal<AfterSale[]>([]);
  readonly audit = signal<Audit[]>([]);
  readonly register = signal<RegisterSession|null>(null);
  readonly search = signal('');
  readonly posTerm = signal('');
  readonly cart = signal<(CartQuantity & { nome:string; sku:string; preco:number; disponivel:number })[]>([]);
  readonly receipt = signal<Order|null>(null);
  readonly editProduct = signal<number|null|undefined>(undefined);
  readonly productPanel = signal<ProductPanel>('information');
  readonly activeProduct = computed(()=>this.products().find(product=>product.id === this.editProduct()));
  readonly catalogEditor = signal<CatalogEditor | null>(null);
  readonly editorError = signal('');
  readonly categories = signal<Category[]>([]);
  readonly suppliers = signal<Supplier[]>([]);
  readonly categoryById = computed(()=>new Map(this.categories().map(category=>[category.id, category])));
  readonly parentChoices = computed(()=>{
    const currentId = this.catalogEditor()?.id;
    const categoryById = this.categoryById();
    const currentParent = currentId == null ? undefined : categoryById.get(currentId)?.paiId;
    return this.categories().filter(category=>{
      if (category.id === currentParent && category.id !== currentId) return true;
      if (!category.ativo) return false;
      const seen = new Set<number>();
      let cursor: Category | undefined = category;
      while (cursor) {
        if (cursor.id === currentId || seen.has(cursor.id)) return false;
        seen.add(cursor.id);
        cursor = cursor.paiId == null ? undefined : categoryById.get(cursor.paiId);
      }
      return true;
    });
  });
  readonly editStock = signal<StockRow|null>(null);
  readonly stockLog = signal<StockLog[]>([]);
  readonly selectedRequest = signal<number|null>(null);
  readonly methods = METHODS;
  readonly imageAccept = IMAGE_TYPES.join(',');
  readonly maxProductImages = MAX_PRODUCT_IMAGES;
  readonly navigation: {id:Tab;label:string;icon:string;permission?:string}[] = [
    {id:'dashboard',label:'Visão geral',icon:'dashboard'},
    {id:'pedidos',label:'Pedidos',icon:'cart',permission:'PEDIDOS'},
    {id:'catalogo',label:'Catálogo',icon:'grid',permission:'CATALOGO'},
    {id:'categorias',label:'Categorias',icon:'tag',permission:'CATALOGO'},
    {id:'fornecedores',label:'Fornecedores',icon:'truck',permission:'CATALOGO'},
    {id:'estoque',label:'Estoque',icon:'package',permission:'ESTOQUE'},
    {id:'pdv',label:'Frente de caixa',icon:'monitor',permission:'CAIXA'},
    {id:'caixa',label:'Sessão de caixa',icon:'cash',permission:'CAIXA'},
    {id:'pos-venda',label:'Pós-venda',icon:'refresh',permission:'PEDIDOS'},
    {id:'conteudo',label:'Conteúdo',icon:'content',permission:'CATALOGO'},
    {id:'auditoria',label:'Auditoria',icon:'shield'}
  ];
  readonly accessible = computed(()=>this.navigation.filter(t=>!t.permission || this.user()?.permissoes.includes(t.permission)));
  readonly visibleProducts = computed(()=>this.products().filter(p=>searchKey(p.nome+' '+p.variacoes.map(v=>v.sku).join(' ')).includes(searchKey(this.search()))));
  readonly visibleCategories = computed(()=>this.categories().filter(c=>searchKey(c.nome+' '+c.slug).includes(searchKey(this.search()))));
  readonly visibleSuppliers = computed(()=>this.suppliers().filter(s=>searchKey(s.nome+' '+(s.email ?? '')).includes(searchKey(this.search()))));
  readonly stock = computed(()=>this.visibleProducts().flatMap(product=>product.variacoes.map(variant=>({product,variant}))));
  readonly posMatches = computed(()=>this.posProducts().flatMap(product=>product.variacoes.filter(v=>v.ativo).map(variant=>({product,variant})))
    .filter(({product,variant})=>searchKey([product.nome,variant.sku,variant.codigoBarras].join(' ')).includes(searchKey(this.posTerm()))).slice(0,30));
  readonly attrGroups = computed(()=>[...new Map(this.refs().atributos.map(value=>[value.atributoId,value.nome])).entries()]);
  readonly saleSubtotal = computed(()=>this.cart().reduce((sum,row)=>sum+Math.round(row.preco*100)*row.quantidade,0)/100);

  auth = { email:'',senha:'' };
  range = 30;
  channel = 'TODOS';
  tracking = '';
  productForm = cleanProduct();
  variantForm = cleanVariant();
  stockForm = { quantidade:0,motivo:'',custoEntrada:null as number|null };
  banner: Banner = { titulo:'',imagem:'',ativo:false };
  bannerImage: ImageDraft | null = null;
  categoryForm = { nome:'',slug:'',paiId:null as number|null };
  categoryImage: ImageDraft | null = null;
  supplierForm = { nome:'',email:'' };
  openAmount = 0;
  movement = { tipo:'SUPRIMENTO',valor:0,motivo:'' };
  closeForm = { dinheiro:0,pix:0,credito:0,debito:0,motivo:'' };
  payments = emptyPayments();
  discount = 0;
  requestReason = '';
  restock = 0;
  private saleKey = '';
  currency = currency;
  status = status;

  constructor() {
    window.addEventListener('online',()=>this.online.set(true));
    window.addEventListener('offline',()=>this.online.set(false));
    if (this.api.session()) void this.run(async()=>{
      this.user.set(await this.api.get<User>('/auth/eu'));
      await this.load();
    });
  }

  async login() {
    await this.run(async()=>{
      const result = await this.api.post<Session>('/auth/gestao',this.auth);
      this.auth.senha = '';
      this.api.save(result);
      this.user.set(result.usuario);
      await this.load();
    });
  }

  async logout() {
    try { await this.api.post('/auth/sair'); } catch { /* Clear the local session on a network error. */ }
    this.api.save(null);
    this.user.set(null);
    this.tab.set('dashboard');
    this.cart.set([]);
    this.receipt.set(null);
    this.closeProduct();
    this.closeCatalogEditor();
    this.clearBannerImage();
  }

  async select(tab: Tab) {
    this.tab.set(tab);
    this.search.set('');
    this.success.set('');
    this.order.set(null);
    this.closeProduct();
    this.closeCatalogEditor();
    this.clearBannerImage();
    this.editStock.set(null);
    this.selectedRequest.set(null);
    await this.refresh();
  }

  async refresh() { await this.run(()=>this.load()); }

  private async load() {
    switch (this.tab()) {
      case 'dashboard': this.dashboard.set(await this.api.get<Dashboard>('/gestao/dashboard?dias='+this.range)); break;
      case 'pedidos': this.orders.set(await this.api.get<Order[]>('/gestao/pedidos')); break;
      case 'catalogo':
        this.refs.set(await this.api.get<References>('/gestao/referencias'));
        this.products.set(await this.api.get<Product[]>('/gestao/produtos'));
        break;
      case 'categorias': this.categories.set(await this.api.get<Category[]>('/gestao/categorias')); break;
      case 'fornecedores': this.suppliers.set(await this.api.get<Supplier[]>('/gestao/fornecedores')); break;
      case 'estoque': this.products.set(await this.api.get<Product[]>('/gestao/estoque')); break;
      case 'pdv':
        this.register.set(await this.api.get<RegisterSession>('/gestao/caixa'));
        this.posProducts.set(await this.api.get<Product[]>('/gestao/pdv/catalogo'));
        break;
      case 'caixa': this.setRegister(await this.api.get<RegisterSession>('/gestao/caixa')); break;
      case 'pos-venda': this.afterSales.set(await this.api.get<AfterSale[]>('/gestao/pos-venda')); break;
      case 'conteudo': this.banner = await this.api.get<Banner>('/catalogo/banner'); break;
      case 'auditoria': this.audit.set(await this.api.get<Audit[]>('/gestao/auditoria')); break;
    }
  }

  async download() {
    await this.run(async()=>{
      const blob = await this.api.download('/gestao/vendas.csv?dias='+this.range+'&canal='+this.channel);
      const link = document.createElement('a');
      link.href = URL.createObjectURL(blob);
      link.download = 'vendas-vira-rua.csv';
      link.click();
      setTimeout(()=>URL.revokeObjectURL(link.href),1000);
    });
  }

  nextStatus(order: Order) {
    return ({AGUARDANDO_ACEITE:'ACEITO',ACEITO:'EM_PREPARO',EM_PREPARO:'A_CAMINHO',A_CAMINHO:'ENTREGUE'} as Record<string,string>)[order.status];
  }

  async openOrder(id: number) {
    this.tracking = '';
    await this.run(async()=>this.order.set(await this.api.get<Order>('/gestao/pedidos/'+id)));
  }

  async advance(order: Order) {
    await this.run(async()=>{
      this.order.set(await this.api.post<Order>('/gestao/pedidos/'+order.id+'/status',{status:this.nextStatus(order),rastreio:this.tracking || null}));
      await this.load();
      this.success.set('Pedido atualizado.');
    });
  }

  delivery(order: Order): string {
    if (!order.endereco) return '';
    try {
      const a = JSON.parse(order.endereco);
      return [a.destinatario,[a.logradouro,a.numero,a.complemento].filter(Boolean).join(', '),[a.bairro,a.cidade,a.uf,a.cep].filter(Boolean).join(' · ')].join(' — ');
    } catch { return ''; }
  }

  product(product?: Product) {
    this.closeProduct();
    this.editProduct.set(product?.id ?? null);
    this.productForm = product ? {
      nome:product.nome,slug:product.slug,descricao:product.descricao,marcaId:product.marcaId ?? null,
      fornecedorId:product.fornecedorId ?? null,precoBase:product.precoBase ?? null,ativo:product.ativo,destaque:product.destaque,
      categorias:product.categorias.map(c=>c.id),colecoes:product.colecoes.map(c=>c.id),
      imagens:product.imagens.map((src, index)=>({src, name:'Imagem ' + (index + 1)}))
    } : cleanProduct();
  }

  closeProduct() {
    this.productForm.imagens.forEach(image=>this.releaseImagePreview(image));
    this.productForm = cleanProduct();
    this.editProduct.set(undefined);
    this.productPanel.set('information');
  }

  moveProductTab(event: KeyboardEvent, information: HTMLButtonElement, variants: HTMLButtonElement) {
    if (variants.disabled || !['ArrowLeft', 'ArrowRight', 'Home', 'End'].includes(event.key)) return;
    event.preventDefault();
    const showVariants = event.key === 'End' || (event.key !== 'Home' && this.productPanel() === 'information');
    this.productPanel.set(showVariants ? 'variants' : 'information');
    (showVariants ? variants : information).focus();
  }

  chooseProductImages(input: HTMLInputElement) {
    const files = Array.from(input.files ?? []);
    input.value = '';
    if (!files.length) return;
    if (this.productForm.imagens.length + files.length > MAX_PRODUCT_IMAGES) {
      this.error.set('Cada produto pode ter até ' + MAX_PRODUCT_IMAGES + ' imagens.');
      return;
    }
    if (!this.validateImages(files)) return;
    this.productForm.imagens.push(...files.map(file=>this.previewImage(file)));
  }

  removeProductImage(index: number) {
    const [image] = this.productForm.imagens.splice(index, 1);
    if (image) this.releaseImagePreview(image);
  }

  moveProductImage(index: number, offset: -1 | 1) {
    const images = this.productForm.imagens;
    const target = index + offset;
    if (target < 0 || target >= images.length) return;
    [images[index], images[target]] = [images[target], images[index]];
  }

  productSlug(value: string) {
    this.productForm.nome=value;
    if (this.editProduct()===null) this.productForm.slug=searchKey(value).replace(/[^a-z0-9]+/g,'-').replace(/^-|-$/g,'');
  }

  async saveProduct() {
    const id = this.editProduct();
    if (id === undefined) return;
    await this.run(async()=>{
      const {imagens, ...fields} = this.productForm;
      for (const [index, image] of imagens.entries()) {
        if (image.file) imagens[index] = await this.uploadImage(image, image.file);
      }
      this.uploadStatus.set('');
      const payload = {...fields, imagens:imagens.map(image=>image.src)};
      if (id === null) {
        const result = await this.api.post<{id:number}>('/gestao/produtos',payload);
        this.editProduct.set(result.id);
        this.productPanel.set('variants');
      } else {
        await this.api.put('/gestao/produtos/'+id,payload);
      }
      await this.load();
      this.success.set(id?'Produto atualizado.':'Produto criado. Cadastre a primeira variação e publique quando estiver pronto.');
    });
  }

  variant(variant?: Variant) {
    this.variantForm = variant ? {
      sku:variant.sku,codigoBarras:variant.codigoBarras ?? '',preco:variant.precoProprio ?? null,ativo:variant.ativo,
      valores:Object.fromEntries(variant.atributos.map(a=>[a.atributoId,a.id])),limiteBaixo:variant.limiteBaixo ?? 3
    } : cleanVariant();
    this.openCatalogEditor({kind:'variant', id:variant?.id ?? null});
  }

  async saveVariant() {
    const id = this.editProduct();
    if (id == null) return;
    const payload = {...this.variantForm,valores:Object.values(this.variantForm.valores).filter(value=>value!==null)};
    await this.saveCatalogEntry('variant', '/gestao/produtos/'+id+'/variacoes', ()=>payload, 'Variação salva.');
  }

  category(category?: Category) {
    this.categoryForm = {nome:category?.nome ?? '', slug:category?.slug ?? '', paiId:category?.paiId ?? null};
    this.clearCategoryImage();
    if (category?.imagem) this.categoryImage = {src:category.imagem, name:'Foto da categoria'};
    this.openCatalogEditor({kind:'category', id:category?.id ?? null});
  }

  chooseCategoryImage(input: HTMLInputElement) {
    const file = input.files?.[0];
    input.value = '';
    if (!file || !this.validateImages([file], this.editorError)) return;
    this.clearCategoryImage();
    this.categoryImage = this.previewImage(file);
  }

  clearCategoryImage() {
    if (this.categoryImage) this.releaseImagePreview(this.categoryImage);
    this.categoryImage = null;
  }

  supplier(supplier?: Supplier) {
    this.supplierForm = {nome:supplier?.nome ?? '', email:supplier?.email ?? ''};
    this.openCatalogEditor({kind:'supplier', id:supplier?.id ?? null});
  }

  async saveCategory() {
    const message = this.catalogEditor()?.id == null ? 'Categoria cadastrada.' : 'Categoria atualizada.';
    await this.saveCatalogEntry('category', '/gestao/categorias', async()=>{
      const draft = this.categoryImage;
      if (draft?.file) this.categoryImage = await this.uploadImage(draft, draft.file);
      this.uploadStatus.set('');
      return {...this.categoryForm, imagem:this.categoryImage?.src, removerImagem:this.categoryImage === null};
    }, message);
  }

  async saveSupplier() {
    const message = this.catalogEditor()?.id == null ? 'Fornecedor cadastrado.' : 'Fornecedor atualizado.';
    const payload = {...this.supplierForm,email:this.supplierForm.email.trim() || null};
    await this.saveCatalogEntry('supplier', '/gestao/fornecedores', ()=>payload, message);
  }

  private openCatalogEditor(editor: CatalogEditor) {
    this.editorError.set('');
    this.catalogEditor.set(editor);
    afterNextRender(()=>{
      const dialog = this.catalogDialog()?.nativeElement;
      if (this.catalogEditor() === editor && dialog && !dialog.open) dialog.showModal();
    }, {injector:this.injector});
  }

  closeCatalogEditor() {
    this.catalogDialog()?.nativeElement.close();
    this.catalogEditor.set(null);
    this.clearCategoryImage();
  }

  cancelCatalogEditor(event: Event) {
    event.preventDefault();
    if (!this.busy()) this.closeCatalogEditor();
  }

  private async saveCatalogEntry(kind: CatalogEditor['kind'], path: string, buildPayload: ()=>object | Promise<object>, success: string) {
    const editor = this.catalogEditor();
    if (editor?.kind !== kind) return;
    await this.run(async()=>{
      const payload = await buildPayload();
      if (editor.id === null) await this.api.post(path, payload);
      else await this.api.put(path+'/'+editor.id, payload);
      this.closeCatalogEditor();
      await this.load();
      this.success.set(success);
    }, this.editorError);
  }

  async inspectStock(row: StockRow) {
    this.editStock.set(row);
    this.stockForm={quantidade:0,motivo:'',custoEntrada:null};
    await this.run(async()=>this.stockLog.set(await this.api.get<StockLog[]>('/gestao/estoque/'+row.variant.id+'/movimentos')));
  }

  async adjustStock() {
    const row = this.editStock();
    if (!row) return;
    await this.run(async()=>{
      await this.api.post('/gestao/estoque/'+row.variant.id,this.stockForm);
      this.editStock.set(null);
      await this.load();
      this.success.set('Estoque ajustado.');
    });
  }

  addPos(row: StockRow) {
    const v=row.variant;
    if (!this.register()?.aberto || v.disponivel<1) return;
    const current=this.cart().find(item=>item.variacaoId===v.id);
    if (current) this.countPos(v.id,1);
    else this.cart.update(lines=>[...lines,{variacaoId:v.id,quantidade:1,nome:row.product.nome,sku:v.sku,preco:v.preco,disponivel:v.disponivel}]);
    this.saleKey='';
  }

  countPos(id: number,change: number) {
    this.cart.update(lines=>lines.flatMap(item=>{
      if (item.variacaoId!==id) return [item];
      const qty=item.quantidade+change;
      return qty<=0 ? [] : [{...item,quantidade:Math.min(qty,item.disponivel,99)}];
    }));
    this.saleKey='';
  }

  scan() {
    if (!this.posTerm().trim()) return;
    const search=searchKey(this.posTerm());
    const exact=this.posMatches().find(row=>searchKey(row.variant.sku)===search || row.variant.codigoBarras===search);
    const match=exact ?? (this.posMatches().length===1 ? this.posMatches()[0] : undefined);
    if (match?.variant.disponivel) { this.addPos(match); this.posTerm.set(''); }
  }

  total() { return Math.max(0,Math.round((this.saleSubtotal()-(this.discount || 0))*100)/100); }
  paid() { return Math.round(METHODS.reduce((s,m)=>s+(this.payments[m] || 0),0)*100)/100; }
  change() { return Math.max(0,this.paid()-this.total()); }
  resetKey() { this.saleKey=''; }

  async sell() {
    await this.run(async()=>{
      this.saleKey ||= crypto.randomUUID();
      const items=this.cart().map(({variacaoId,quantidade})=>({variacaoId,quantidade}));
      const pagamentos=METHODS.filter(m=>this.payments[m]>0).map(m=>({metodo:m,valor:this.payments[m]}));
      const order=await this.api.post<Order>('/gestao/pdv/vendas',{itens:items,pagamentos,desconto:this.discount || 0,chave:this.saleKey});
      this.receipt.set(order);
      this.cart.set([]);
      this.payments=emptyPayments();
      this.discount=0;
      this.saleKey='';
      await this.load();
      this.success.set('Venda concluída.');
    });
  }

  print() { window.print(); }

  private setRegister(session: RegisterSession) {
    this.register.set(session);
    const e=session.esperado;
    this.closeForm={dinheiro:e?.DINHEIRO ?? 0,pix:e?.PIX ?? 0,credito:e?.CREDITO ?? 0,debito:e?.DEBITO ?? 0,motivo:''};
  }

  async openRegister() {
    await this.run(async()=>{
      this.setRegister(await this.api.post<RegisterSession>('/gestao/caixa/abrir',{saldoInicial:this.openAmount}));
      this.success.set('Caixa aberto.');
    });
  }

  async changeRegister() {
    await this.run(async()=>{
      this.setRegister(await this.api.post<RegisterSession>('/gestao/caixa/movimento',this.movement));
      this.movement={tipo:'SUPRIMENTO',valor:0,motivo:''};
      this.success.set('Movimento registrado.');
    });
  }

  async closeRegister() {
    await this.run(async()=>{
      this.setRegister(await this.api.post<RegisterSession>('/gestao/caixa/fechar',{...this.closeForm,motivo:this.closeForm.motivo || null}));
      this.success.set('Caixa fechado.');
    });
  }

  review(request: AfterSale) {
    this.selectedRequest.set(request.id);
    this.requestReason='';
    this.restock=request.quantidade ?? 0;
  }

  async decide(request: AfterSale,action: string) {
    await this.run(async()=>{
      await this.api.post('/gestao/pos-venda/'+request.id,{acao:action,motivo:this.requestReason || null,
        unidadesVendaveis:action==='CONFERIR'?this.restock:null});
      this.selectedRequest.set(null);
      await this.load();
      this.success.set('Solicitação atualizada.');
    });
  }

  async saveBanner() {
    await this.run(async()=>{
      const draft = this.bannerImage;
      if (draft?.file) this.bannerImage = await this.uploadImage(draft, draft.file);
      this.uploadStatus.set('');
      const banner = {...this.banner, imagem:this.bannerImage?.src ?? this.banner.imagem};
      await this.api.put('/gestao/banner',banner);
      this.banner = banner;
      this.clearBannerImage();
      this.success.set('Banner atualizado.');
    });
  }

  chooseBannerImage(input: HTMLInputElement) {
    const file = input.files?.[0];
    input.value = '';
    if (!file || !this.validateImages([file])) return;
    this.clearBannerImage();
    this.bannerImage = this.previewImage(file);
  }

  clearBannerImage() {
    if (this.bannerImage) this.releaseImagePreview(this.bannerImage);
    this.bannerImage = null;
  }

  private validateImages(files: File[], errorTarget = this.error): boolean {
    errorTarget.set('');
    for (const file of files) {
      if (!IMAGE_TYPES.includes(file.type)) {
        errorTarget.set('Escolha um arquivo JPEG, PNG ou WebP para a imagem.');
        return false;
      }
      if (!file.size || file.size > MAX_IMAGE_BYTES) {
        errorTarget.set('O arquivo ' + file.name + ' está vazio ou excede 5 MB.');
        return false;
      }
    }
    return true;
  }

  private previewImage(file: File): ImageDraft {
    return {src:URL.createObjectURL(file), name:file.name, file};
  }

  private releaseImagePreview(image: ImageDraft) {
    if (image.file) URL.revokeObjectURL(image.src);
  }

  private async uploadImage(image: ImageDraft, file: File): Promise<ImageDraft> {
    this.uploadStatus.set('Enviando ' + image.name + '…');
    const imagemBase64 = await new Promise<string>((resolve, reject)=>{
      const reader = new FileReader();
      reader.onload = () => resolve(String(reader.result));
      reader.onerror = () => reject(new ImageReadError('Não foi possível ler o arquivo ' + file.name + '.'));
      reader.readAsDataURL(file);
    });
    const {url} = await this.api.post<{url: string}>('/gestao/imagens', {imagemBase64});
    this.releaseImagePreview(image);
    return {src:url, name:image.name};
  }

  attrs(v: Variant) { return v.atributos.map(a=>a.valor).join(' / ') || 'Padrão'; }
  date(value: string) {
    const normalized=value.includes('T')?value:value.replace(' ','T');
    return new Date(/Z|[+-]\d\d:\d\d$/.test(normalized)?normalized:normalized+'Z').toLocaleString('pt-BR',{dateStyle:'short',timeStyle:'short'});
  }
  caption() { return this.navigation.find(item=>item.id===this.tab())?.label; }

  private async run(action: ()=>Promise<void>, errorTarget = this.error) {
    if (this.busy()) return;
    this.busy.set(true);
    this.error.set('');
    errorTarget.set('');
    this.success.set('');
    try { await action(); }
    catch (error) {
      if (error && typeof error==='object' && 'status' in error && error.status===401 && this.user()) {
        this.api.save(null);
        this.closeCatalogEditor();
        this.user.set(null);
        this.closeProduct();
        this.clearBannerImage();
      }
      const target = this.catalogEditor() ? errorTarget : this.error;
      target.set(error instanceof ImageReadError ? error.message : message(error));
    } finally {
      this.uploadStatus.set('');
      this.busy.set(false);
    }
  }
}
