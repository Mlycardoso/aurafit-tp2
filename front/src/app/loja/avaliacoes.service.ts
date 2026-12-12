import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { API_BASE_URL } from '../auth/auth.service';

export interface AvaliacaoPublica { id:number; autor:string; nota:number; comentario:string; data:string; }
export interface PaginaAvaliacoes { items:AvaliacaoPublica[]; page:number; pageSize:number; totalItems:number; totalPages:number; }
export interface ElegibilidadeAvaliacao { podeAvaliar:boolean; jaAvaliou:boolean; pedidoId:number|null; }
@Injectable({providedIn:'root'})
export class AvaliacoesService {
 private readonly http=inject(HttpClient); private readonly base=`${API_BASE_URL}/vitrine/produtos`;
 listar(id:number,page=0,pageSize=10):Observable<PaginaAvaliacoes>{return this.http.get<PaginaAvaliacoes>(`${this.base}/${id}/avaliacoes`,{params:new HttpParams().set('page',page).set('pageSize',pageSize)});}
 elegibilidade(id:number):Observable<ElegibilidadeAvaliacao>{return this.http.get<ElegibilidadeAvaliacao>(`${this.base}/${id}/avaliacoes/elegibilidade`);}
 criar(id:number,pedidoId:number,nota:number,comentario:string):Observable<AvaliacaoPublica>{return this.http.post<AvaliacaoPublica>(`${this.base}/${id}/avaliacoes`,{pedidoId,nota,comentario});}
}
