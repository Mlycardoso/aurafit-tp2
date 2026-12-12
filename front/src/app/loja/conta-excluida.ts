import { Component } from '@angular/core';
import { RouterLink } from '@angular/router';
@Component({standalone:true,imports:[RouterLink],template:`<main class="goodbye"><h1>Solicitação concluída</h1><p>Sua conta foi desativada e os dados pessoais vinculados foram anonimizados. Os registros de pedidos foram mantidos sem identificação pessoal.</p><a routerLink="/loja">Voltar para a loja</a></main>`,styles:[`.goodbye{max-width:680px;margin:10vh auto;padding:24px;line-height:1.6}.goodbye a{display:inline-flex;align-items:center;min-height:44px;color:var(--acao);font-weight:700}`]})
export class ContaExcluida {}
