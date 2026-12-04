import { TestBed } from '@angular/core/testing';

import { DialogHost } from './dialog-host';
import { DialogService } from './dialog.service';

describe('DialogService', () => {
  it('résout la promesse selon le choix de l\'utilisateur', async () => {
    const s = TestBed.inject(DialogService);
    const p1 = s.confirm({ title: 'Supprimer ?' });
    s.close({ values: {}, checked: false });
    expect(await p1).toBe(true);
    const p2 = s.confirm({ title: 'Supprimer ?' });
    s.close(null);
    expect(await p2).toBe(false);
  });

  it('action irréversible : bouton actif seulement après saisie exacte du texte', async () => {
    // jsdom ne gère pas showModal : simulé
    HTMLDialogElement.prototype.showModal ??= function (this: HTMLDialogElement) { this.setAttribute('open', ''); };
    HTMLDialogElement.prototype.close ??= function (this: HTMLDialogElement) { this.removeAttribute('open'); };
    const fixture = TestBed.createComponent(DialogHost);
    const s = TestBed.inject(DialogService);
    const result = s.open({ title: 'Remise à zéro', requireText: 'REMISE A ZERO', checkbox: { label: 'Supprimer les inscrits' } });
    await fixture.whenStable();
    const host = fixture.componentInstance;
    expect(host.canSubmit()).toBe(false);
    host.typed = 'remise a zero';
    expect(host.canSubmit()).toBe(false);
    host.typed = 'REMISE A ZERO';
    host.checked = true;
    expect(host.canSubmit()).toBe(true);
    host.submit();
    expect(await result).toEqual({ values: {}, checked: true });
  });

  it('champs obligatoires et valeurs saisies', async () => {
    HTMLDialogElement.prototype.showModal ??= function (this: HTMLDialogElement) { this.setAttribute('open', ''); };
    const fixture = TestBed.createComponent(DialogHost);
    const s = TestBed.inject(DialogService);
    const result = s.open({ title: 'Corriger', fields: [{ key: 'email', label: 'E-mail', value: 'a@b.sn', required: true }] });
    await fixture.whenStable();
    const host = fixture.componentInstance;
    expect(host.values['email']).toBe('a@b.sn');
    host.values['email'] = '  ';
    expect(host.canSubmit()).toBe(false);
    host.values['email'] = 'c@d.sn';
    host.submit();
    expect((await result)?.values['email']).toBe('c@d.sn');
  });
});
