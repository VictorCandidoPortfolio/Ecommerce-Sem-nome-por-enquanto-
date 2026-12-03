import { HttpClient, HttpHeaders } from '@angular/common/http';
import { inject, Injectable, InjectionToken, PLATFORM_ID } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import { firstValueFrom } from 'rxjs';

export const API_ORIGIN = new InjectionToken<string>('API origin', { factory: () => '' });
export const SESSION_KEY = new InjectionToken<string>('Session storage key');

export interface Reference { id: number; nome: string; slug: string; paiId?: number; imagem?: string }
export interface Attribute { id: number; atributoId: number; nome: string; valor: string }
export interface Variant {
  id: number; sku: string; disponivel: number; preco: number; ativo: boolean; atributos: Attribute[];
  codigoBarras?: string; precoProprio?: number; fisico?: number; reservado?: number; custo?: number; limiteBaixo?: number;
}
export interface Product {
  id: number; nome: string; slug: string; descricao: string; imagens: string[]; destaque: boolean; ativo: boolean;
  categorias: Reference[]; colecoes: Reference[]; marca?: string; marcaId?: number; fornecedorId?: number; precoBase?: number;
  variacoes: Variant[]; menorPreco: number; maiorPreco: number; disponivel: number;
}
export interface References {
  categorias: Reference[]; marcas: Reference[]; colecoes: Reference[]; fornecedores?: Reference[]; atributos: Attribute[];
}
export interface CartQuantity { variacaoId: number; quantidade: number }
export interface CartItem extends CartQuantity {
  sku: string; nome: string; slug: string; disponivel: number; imagem?: string; atributos: Attribute[]; preco: number; ultimoPreco: number;
}
export interface User { id: number; nome: string; email: string; clienteId?: number; funcionarioId?: number; permissoes: string[] }
export interface Session { token: string; usuario: User }
export interface Banner { titulo: string; imagem: string; ativo: boolean }
export interface Address {
  cep: string; logradouro: string; numero: string; complemento: string; bairro: string; cidade: string; uf: string; destinatario: string;
}
export interface Quote { subtotal: number; desconto: number; frete: number; total: number; prazoDias: number }
export interface OrderItem { id: number; nome: string; sku: string; quantidade: number; preco: number; total: number }
export interface Order {
  id: number; numero: string; status: string; canal: string; subtotal: number; desconto: number; frete: number; total: number;
  criadoEm: string; expiraEm?: string; troco?: number; cliente?: string; endereco?: string; itens: OrderItem[];
  historico: { status: string; ocorreuEm?: string; ocorridoEm: string; motivo?: string }[];
  pagamentos: { metodo: string; status: string; valor: number }[];
  entrega?: { status: string; rastreio?: string; prazoPrevisto?: string };
}
export interface AfterSale {
  id: number; tipo: string; status: string; motivo: string; numero: string; pedidoId: number;
  decisao?: string; item?: string; quantidade?: number; reembolso?: number;
}
export interface Notice { id: number; titulo: string; mensagem: string; lidaEm?: string }

@Injectable({ providedIn: 'root' })
export class Api {
  private readonly http = inject(HttpClient);
  private readonly origin = inject(API_ORIGIN);
  private readonly sessionKey = inject(SESSION_KEY);
  private readonly browser = isPlatformBrowser(inject(PLATFORM_ID));

  session(): Session | null {
    if (!this.browser) return null;
    try { return JSON.parse(sessionStorage.getItem(this.sessionKey) ?? 'null') as Session | null; }
    catch { return null; }
  }

  save(value: Session | null) {
    if (!this.browser) return;
    try {
      if (value) sessionStorage.setItem(this.sessionKey, JSON.stringify(value));
      else sessionStorage.removeItem(this.sessionKey);
    } catch { /* A storage policy can limit the session to this page. */ }
    this.active = value;
  }

  private active: Session | null | undefined;

  get<T>(path: string) { return this.request<T>('GET', path); }
  post<T>(path: string, body: unknown = {}) { return this.request<T>('POST', path, body); }
  put<T>(path: string, body: unknown) { return this.request<T>('PUT', path, body); }

  download(path: string) {
    return firstValueFrom(this.http.get(this.origin + '/api' + path, { headers: this.headers(), responseType: 'blob' }));
  }

  private headers() {
    const token = (this.active === undefined ? this.session() : this.active)?.token;
    return token ? new HttpHeaders({ Authorization: 'Bearer ' + token }) : new HttpHeaders();
  }

  private request<T>(method: string, path: string, body?: unknown) {
    return firstValueFrom(this.http.request<T>(method, this.origin + '/api' + path, { body, headers: this.headers() }));
  }
}

export function message(error: unknown): string {
  if (error && typeof error === 'object' && 'error' in error && error.error && typeof error.error === 'object'
      && 'mensagem' in error.error && typeof error.error.mensagem === 'string') return error.error.mensagem;
  return 'Não foi possível concluir a operação. Confira a conexão e tente novamente.';
}

export function currency(value: number | undefined | null): string {
  return (value ?? 0).toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' });
}

export function searchKey(value: string): string {
  return value.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase().trim();
}

export function status(value: string): string {
  return ({
    AGUARDANDO_PAGAMENTO: 'Aguardando pagamento', AGUARDANDO_ACEITE: 'Aguardando aceite',
    ACEITO: 'Aceito', EM_PREPARO: 'Em preparo', A_CAMINHO: 'A caminho', ENTREGUE: 'Entregue',
    CANCELADO: 'Cancelado', CONCLUIDO: 'Concluído', APROVADO: 'Aprovado', PENDENTE: 'Pendente',
    RECUSADO: 'Recusado', EXPIRADO: 'Expirado', PARCIALMENTE_REEMBOLSADO: 'Reembolso parcial',
    REEMBOLSADO: 'Reembolsado', SOLICITADO: 'Em análise', FINALIZADO: 'Finalizado',
    AGUARDANDO_RETORNO: 'Aguardando retorno', CANCELAMENTO: 'Cancelamento', DEVOLUCAO: 'Devolução',
    DINHEIRO: 'Dinheiro', PIX: 'Pix', CREDITO: 'Crédito', DEBITO: 'Débito', PDV: 'PDV', ONLINE: 'Online'
  } as Record<string,string>)[value] ?? value;
}
