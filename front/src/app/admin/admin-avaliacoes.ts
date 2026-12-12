import { Component, inject, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import { HttpClient, HttpParams } from '@angular/common/http';
import { API_BASE_URL } from '../auth/auth.service';

type Review = { id:number; produto:string; nota:number; comentario:string; autor:string; status:string; data:string };
@Component({selector:'app-admin-avaliacoes', imports:[DatePipe], templateUrl:'./admin-avaliacoes.html', styleUrl:'./admin-avaliacoes.scss'})
export class AdminAvaliacoes {
 private http=inject(HttpClient); readonly rows=signal<Review[]>([]); readonly status=signal(''); readonly page=signal(0); readonly totalPages=signal(0); readonly confirmar=signal<number|null>(null); readonly error=signal('');
 constructor(){this.carregar()}
 carregar(){let params=new HttpParams().set('page',this.page()).set('pageSize',20);if(this.status())params=params.set('status',this.status());this.http.get<any>(`${API_BASE_URL}/admin/avaliacoes`,{params}).subscribe({next:r=>{this.rows.set(r.items);this.totalPages.set(Math.max(1,r.totalPages));this.error.set('')},error:()=>this.error.set('Não foi possível carregar as avaliações.')})}
 moderar(r:Review,acao:'aprovar'|'ocultar'){this.http.patch<Review>(`${API_BASE_URL}/admin/avaliacoes/${r.id}/${acao}`,{}).subscribe({next:atualizada=>{this.rows.update(itens=>itens.map(x=>x.id===r.id?atualizada:x));this.confirmar.set(null)},error:()=>this.error.set('Não foi possível atualizar a avaliação.')})}
}
