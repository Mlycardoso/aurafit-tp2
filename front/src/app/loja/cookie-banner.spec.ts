import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { CookieBanner } from './cookie-banner';

describe('CookieBanner', () => {
  beforeEach(() => TestBed.configureTestingModule({ imports: [CookieBanner], providers: [provideRouter([])] }));

  it('apresenta opções iguais e oculta depois da escolha', () => {
    const fixture = TestBed.createComponent(CookieBanner);
    fixture.detectChanges();
    const botoes = [...fixture.nativeElement.querySelectorAll('button')] as HTMLButtonElement[];
    expect(fixture.nativeElement.textContent).toContain('política de privacidade');
    expect(botoes).toHaveLength(2);
    expect(botoes[0].className).toBe(botoes[1].className);
    botoes[1].click();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('section')).toBeNull();
  });
});
