import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { DialogService } from 'primeng/dynamicdialog';
import { provideRouter, Router } from '@angular/router';
import { App } from './app';
import { routes } from './app.routes';
import { AuthService } from './auth.service';

const apiPage = (content: Record<string, unknown>[], totalElements = content.length) => ({
  content,
  totalElements,
});

describe('App', () => {
  beforeEach(async () => {
    sessionStorage.clear();
    localStorage.removeItem('cdg-remembered-email');

    await TestBed.configureTestingModule({
      imports: [App],
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter(routes),
        DialogService,
      ],
    }).compileComponents();
  });

  it('should create the app', () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    expect(app).toBeTruthy();
  });

  it('shows whether a timesheet creation date is estimated', () => {
    const app = TestBed.createComponent(App).componentInstance;
    expect(app.columnsByView.timesheets.some((column) => column.key === 'dateCreation')).toBe(true);
    expect(app.cell({ dateCreation: '2026-03-02T00:00:00', dateCreationEstimee: true }, 'dateCreation'))
      .toBe('02/03/2026 (estimée)');
    expect(app.cell({ dateCreation: '2026-03-04T10:20:00', dateCreationEstimee: false }, 'dateCreation'))
      .toBe('04/03/2026');
  });

  it('should render the public landing page sections', async () => {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();
    const compiled = fixture.nativeElement as HTMLElement;
    expect(compiled.querySelector('#accueil h1')?.textContent).toContain('Gérez vos freelances');
    expect(compiled.querySelector('#fonctionnalites')).not.toBeNull();
    expect(compiled.querySelector('#processus')).not.toBeNull();
    expect(compiled.querySelector('#connexion')).not.toBeNull();
  });

  it('should keep the public landing page at / for an authenticated user', () => {
    const fixture = TestBed.createComponent(App);
    TestBed.inject(AuthService).currentUser.set({
      id: 1,
      email: 'user@cdg.ma',
      prenom: 'Utilisateur',
      nom: 'CDG',
      role: 'ADMIN',
    });
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).querySelector('#accueil')).not.toBeNull();
  });

  it('opens project task details in a dialog', async () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    app.user = {
      id: 1,
      email: 'admin@cdg.ma',
      prenom: 'Ilyas',
      nom: 'BENLOUALI',
      role: 'ADMIN',
    };
    fixture.detectChanges();
    app.currentView = 'projects';
    fixture.detectChanges();
    await TestBed.inject(Router).navigateByUrl('/dashboard');
    fixture.detectChanges();

    const http = TestBed.inject(HttpTestingController);
    const opening = app.openDetails({ id: 42, nom: 'Projet de test' });
    await new Promise((resolve) => setTimeout(resolve, 0));
    http.expectOne('/api/projets/42/taches').flush([
      {
        id: 7,
        titre: 'Tâche visible',
        statut: 'EN_COURS',
        avancement: 25,
        dateDebut: '2026-01-01',
      },
      { id: 8, titre: 'Tâche récente', dateDebut: '2026-03-01' },
    ]);
    await new Promise((resolve) => setTimeout(resolve, 0));
    http.expectOne('/api/projets/42/affectations').flush([]);
    await opening;
    fixture.detectChanges();

    expect(app.detailDialogVisible).toBe(true);
    expect(document.querySelector('.p-dialog')?.textContent).toContain('Tâche visible');
    expect(app.detailRows.map((row) => row['id'])).toEqual([8, 7]);
    app.detailDialogVisible = false;
    http.verify();
  });

  it('shows every assigned freelancer in the project task table', async () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    app.user = {
      id: 1,
      email: 'admin@cdg.ma',
      prenom: 'Ilyas',
      nom: 'BENLOUALI',
      role: 'ADMIN',
    };
    fixture.detectChanges();
    app.currentView = 'projects';
    fixture.detectChanges();
    await TestBed.inject(Router).navigateByUrl('/dashboard');
    fixture.detectChanges();

    const http = TestBed.inject(HttpTestingController);
    const opening = app.openDetails({ id: 42, nom: 'Projet de test' });
    await new Promise((resolve) => setTimeout(resolve, 0));
    http.expectOne('/api/projets/42/taches').flush([
      { id: 7, titre: 'Tâche partagée', affectationIds: [51, 52], freelanceNomComplet: '' },
    ]);
    http.expectOne('/api/projets/42/affectations').flush([
      { id: 51, freelanceNomComplet: 'Ada Lovelace' },
      { id: 52, freelanceNomComplet: 'Grace Hopper' },
    ]);
    await opening;

    expect(app.cell(app.detailRows[0], 'freelanceNomComplet')).toBe('Ada Lovelace, Grace Hopper');
    http.verify();
  });

  it('proposes project hours per planned task and accepts a custom quota', async () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    app.selectedProject = { id: 42, nom: 'Projet', heuresPrevues: 100, nombreTachesPrevues: 4 };
    vi.spyOn(app, 'openDetails').mockResolvedValue();
    fixture.detectChanges();

    const creating = app.createTask();
    fixture.detectChanges();
    await fixture.whenStable();
    const hours = document.querySelector('#field-heuresPrevues') as HTMLInputElement;
    const title = document.querySelector('#field-titre') as HTMLInputElement;
    expect(hours.value).toBe('25');
    title.value = 'Nouvelle tâche';
    title.dispatchEvent(new Event('input'));
    hours.value = '17.25';
    hours.dispatchEvent(new Event('input'));
    hours.closest('form')!.dispatchEvent(new Event('submit'));
    await new Promise((resolve) => setTimeout(resolve, 0));
    const http = TestBed.inject(HttpTestingController);
    const request = http.expectOne('/api/projets/42/taches');
    expect(request.request.body.heuresPrevues).toBe(17.25);
    request.flush({});
    await creating;
    http.verify();
  });

  it('opens timesheet entries in a dialog', async () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    app.user = {
      id: 2,
      email: 'cdp.alami@cdg.ma',
      prenom: 'Karim',
      nom: 'EL ALAMI',
      role: 'CHEF_PROJET',
    };
    fixture.detectChanges();
    app.currentView = 'timesheets';
    fixture.detectChanges();
    await TestBed.inject(Router).navigateByUrl('/dashboard');
    fixture.detectChanges();

    const http = TestBed.inject(HttpTestingController);
    const opening = app.openDetails({ id: 9 });
    await new Promise((resolve) => setTimeout(resolve, 0));
    http.expectOne('/api/timesheets/9').flush({
      id: 9,
      semaineDebut: '2026-03-02',
      lignes: [
        {
          id: 1,
          dateSaisie: '2026-03-02',
          projetNom: 'Projet de test',
          tacheTitre: 'Saisie visible',
          heures: 7,
        },
        { id: 2, dateSaisie: '2026-03-05', heures: 2 },
      ],
    });
    await opening;
    fixture.detectChanges();

    expect(app.detailDialogVisible).toBe(true);
    expect(document.querySelector('.p-dialog')?.textContent).toContain('Saisie visible');
    expect(app.detailRows.map((row) => row['id'])).toEqual([2, 1]);
    app.detailDialogVisible = false;
    http.verify();
  });

  it('restores cached page data immediately before refreshing', async () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    app.user = {
      id: 1,
      email: 'admin@cdg.ma',
      prenom: 'Admin',
      nom: 'CDG',
      role: 'ADMIN',
    };
    app.currentView = 'projects';
    const http = TestBed.inject(HttpTestingController);

    const firstLoad = app.loadView();
    await new Promise((resolve) => setTimeout(resolve, 0));
    http
      .expectOne('/api/projets/page?page=0&size=10')
      .flush({ content: [{ id: 42, nom: 'Projet en cache', avancementGlobal: 25 }], totalElements: 1 });
    await firstLoad;

    const freelancersLoad = app.selectView('freelancers');
    await new Promise((resolve) => setTimeout(resolve, 0));
    http.expectOne('/api/freelances/page?page=0&size=10').flush(apiPage([]));
    await freelancersLoad;

    const cachedLoad = app.selectView('projects');
    expect(app.rows[0]['nom']).toBe('Projet en cache');
    expect(app.loading).toBe(false);
    await new Promise((resolve) => setTimeout(resolve, 0));
    http
      .expectOne('/api/projets/page?page=0&size=10')
      .flush({ content: [{ id: 42, nom: 'Projet actualisé', avancementGlobal: 50 }], totalElements: 1 });
    await cachedLoad;

    expect(app.rows[0]['nom']).toBe('Projet actualisé');
    http.verify();
  });

  it.each([
    ['dashboard', '/api/projets', 'dateDebut'],
    ['my-missions', '/api/mes-missions/page?page=0&size=10', 'dateDebut'],
    ['pvs', '/api/pv/page?page=0&size=10', 'semaineDebut'],
    ['my-pvs', '/api/pv/page?page=0&size=10', 'semaineDebut'],
    ['analysis', '/api/alertes/page?page=0&size=10', 'dateCreation'],
    ['billing', '/api/paiements/page?page=0&size=10', 'datePaiement'],
  ] as const)('sorts %s by its business date, newest first', async (view, endpoint, dateKey) => {
    const app = TestBed.createComponent(App).componentInstance;
    const role = view === 'my-missions' || view === 'my-pvs' ? 'FREELANCE' : 'CHEF_PROJET';
    app.user = { id: 1, email: 'user@cdg.ma', prenom: 'User', nom: 'CDG', role };
    app.currentView = view;
    const http = TestBed.inject(HttpTestingController);

    const loading = app.loadView();
    if (view === 'dashboard') http.expectOne('/api/dashboard/kpi').flush({});
    const rows = [
      { id: 1, [dateKey]: '2025-01-01' },
      { id: 2, [dateKey]: null },
      { id: 3, [dateKey]: '2026-03-01' },
      { id: 4, [dateKey]: '2026-03-01' },
      { id: 5, [dateKey]: 'invalid' },
    ];
    const response = http.expectOne(endpoint);
    response.flush(endpoint.includes('/page?') ? apiPage(rows) : rows);
    await loading;

    expect(app.rows.map((row) => row['id'])).toEqual([3, 4, 1, 2, 5]);
    http.verify();
  });

  it('loads project pages from the server and ignores an older page response', async () => {
    const app = TestBed.createComponent(App).componentInstance;
    app.user = { id: 1, email: 'admin@cdg.ma', prenom: 'Admin', nom: 'CDG', role: 'ADMIN' };
    app.currentView = 'projects';
    const http = TestBed.inject(HttpTestingController);

    const first = app.loadView();
    const firstRequest = http.expectOne('/api/projets/page?page=0&size=10');
    app.onProjectPage({ first: 10, rows: 10 });
    const secondRequest = http.expectOne('/api/projets/page?page=1&size=10');
    secondRequest.flush({ content: [{ id: 11, nom: 'Deuxième page' }], totalElements: 11 });
    await new Promise((resolve) => setTimeout(resolve, 0));
    firstRequest.flush({ content: [{ id: 1, nom: 'Première page' }], totalElements: 11 });
    await first;

    expect(app.rows.map((row) => row['id'])).toEqual([11]);
    expect(app.totalRecords).toBe(11);
    http.verify();
  });

  it('shows the first project page without waiting for later pages to preload', async () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    app.user = { id: 1, email: 'admin@cdg.ma', prenom: 'Admin', nom: 'CDG', role: 'ADMIN' };
    app.currentView = 'projects';
    const http = TestBed.inject(HttpTestingController);

    const firstPageLoad = app.loadView();
    http.expectOne('/api/projets/page?page=0&size=10').flush({
      content: [{ id: 1, nom: 'Première page' }],
      totalElements: 25,
    });
    await firstPageLoad;
    await new Promise((resolve) => setTimeout(resolve, 0));
    const nextPageRequest = http.expectOne('/api/projets/page?page=1&size=10');
    const thirdPageRequest = http.expectOne('/api/projets/page?page=2&size=10');

    expect(app.rows.map((row) => row['id'])).toEqual([1]);
    expect(app.loading).toBe(false);
    expect(app.projectPagesPrefetching).toBe(true);

    nextPageRequest.flush({ content: [{ id: 11, nom: 'Deuxième page' }], totalElements: 25 });
    thirdPageRequest.flush({ content: [{ id: 21, nom: 'Troisième page' }], totalElements: 25 });
    await new Promise((resolve) => setTimeout(resolve, 0));
    expect(app.projectPagesPrefetching).toBe(false);

    const nextPageLoad = app.selectView('freelancers');
    http.expectOne('/api/freelances/page?page=0&size=10').flush(apiPage([]));
    await nextPageLoad;
    const cachedProjectPage = app.selectView('projects');
    http.expectOne('/api/projets/page?page=0&size=10').flush({
      content: [{ id: 1, nom: 'Première page actualisée' }],
      totalElements: 25,
    });
    await cachedProjectPage;
    app.onProjectPage({ first: 10, rows: 10 });
    expect(app.rows.map((row) => row['id'])).toEqual([11]);
    await new Promise((resolve) => setTimeout(resolve, 0));
    http.expectOne('/api/projets/page?page=1&size=10').flush({
      content: [{ id: 11, nom: 'Deuxième page actualisée' }],
      totalElements: 25,
    });
    await new Promise((resolve) => setTimeout(resolve, 0));
    expect(app.rows.map((row) => row['id'])).toEqual([11]);
    http.verify();
  });

  it('displays a pending list when navigating away and back before it finishes', async () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    app.user = { id: 1, email: 'admin@cdg.ma', prenom: 'Admin', nom: 'CDG', role: 'ADMIN' };
    const http = TestBed.inject(HttpTestingController);
    await TestBed.inject(Router).navigateByUrl('/dashboard');
    fixture.detectChanges();

    const first = app.selectView('freelancers');
    const freelancers = http.expectOne('/api/freelances/page?page=0&size=10');
    const other = app.selectView('billing');
    const payments = http.expectOne('/api/paiements/page?page=0&size=10');
    const back = app.selectView('freelancers');
    http.expectNone('/api/freelances/page?page=0&size=10');

    payments.flush(apiPage([{ id: 9, reference: 'Ancienne vue' }]));
    freelancers.flush(apiPage([{ id: 1, prenom: 'Freelance', nom: 'visible' }]));
    await Promise.all([first, other, back]);
    fixture.detectChanges();

    expect(app.loading).toBe(false);
    expect(app.rows.map((row) => row['id'])).toEqual([1]);
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Freelance visible');
    http.verify();
  });

  it('renders project pages and restores client pagination on another list', async () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    app.user = { id: 1, email: 'admin@cdg.ma', prenom: 'Admin', nom: 'CDG', role: 'ADMIN' };
    const http = TestBed.inject(HttpTestingController);
    await TestBed.inject(Router).navigateByUrl('/dashboard');
    fixture.detectChanges();

    const projects = app.selectView('projects');
    http.expectOne('/api/projets/page?page=0&size=10').flush({
      content: [{ id: 1, nom: 'Projet première page' }],
      totalElements: 11,
    });
    await projects;
    await new Promise((resolve) => setTimeout(resolve, 0));
    const prefetchedPage = http.expectOne('/api/projets/page?page=1&size=10');
    prefetchedPage.flush({
      content: [{ id: 2, nom: 'Projet deuxième page' }],
      totalElements: 11,
    });
    await new Promise((resolve) => setTimeout(resolve, 0));
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Projet première page');

    (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('.p-paginator-next')!.click();
    fixture.detectChanges();
    http.expectOne('/api/projets/page?page=1&size=10').flush({
      content: [{ id: 2, nom: 'Projet deuxième page' }],
      totalElements: 11,
    });
    await new Promise((resolve) => setTimeout(resolve, 0));
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Projet deuxième page');

    const freelancers = app.selectView('freelancers');
    fixture.detectChanges();
    http.expectOne('/api/freelances/page?page=0&size=10').flush(
      apiPage(Array.from({ length: 10 }, (_, i) => ({ id: i + 1, prenom: 'Freelance', nom: `${i + 1}` })), 11),
    );
    await freelancers;
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Freelance 1');
    expect((fixture.nativeElement as HTMLElement).textContent).not.toContain('Freelance 11');
    const freelancersPage = http.expectOne('/api/freelances/page?page=1&size=10');
    freelancersPage.flush(apiPage([{ id: 11, prenom: 'Freelance', nom: '11' }], 11));
    await new Promise((resolve) => setTimeout(resolve, 0));
    fixture.detectChanges();
    (fixture.nativeElement as HTMLElement).querySelector<HTMLButtonElement>('.p-paginator-next')!.click();
    fixture.detectChanges();
    http.expectOne('/api/freelances/page?page=1&size=10').flush(
      apiPage([{ id: 11, prenom: 'Freelance', nom: '11 actualisé' }], 11),
    );
    await new Promise((resolve) => setTimeout(resolve, 0));
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Freelance 11 actualisé');
    http.verify();
  });

  it('sorts timesheets by week and leaves undated reference tables in their original order', async () => {
    const app = TestBed.createComponent(App).componentInstance;
    app.user = { id: 1, email: 'admin@cdg.ma', prenom: 'Admin', nom: 'CDG', role: 'ADMIN' };
    app.currentView = 'timesheets';
    const http = TestBed.inject(HttpTestingController);

    const loading = app.loadView();
    http.expectOne('/api/timesheets/page?page=0&size=10').flush(apiPage([
      { id: 1, semaineDebut: '2026-01-05' },
      { id: 2, semaineDebut: '2026-03-02' },
    ]));
    await new Promise((resolve) => setTimeout(resolve, 0));
    http.expectOne('/api/paiements/by-timesheets?ids=1&ids=2').flush([]);
    await loading;
    expect(app.rows.map((row) => row['id'])).toEqual([2, 1]);

    const settings = app.selectView('settings');
    http.expectOne('/api/admin/parametres').flush([{ id: 1 }, { id: 3 }]);
    http.expectOne('/api/admin/types-projet').flush([{ id: 2 }, { id: 4 }]);
    await settings;
    expect(app.rows.map((row) => row['id'])).toEqual([1, 3]);
    expect(app.secondaryRows.map((row) => row['id'])).toEqual([2, 4]);
    http.verify();
  });

  it('routes a freelance user to missions instead of the management dashboard', async () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    app.user = {
      id: 8,
      email: 'freelance@cdg.ma',
      prenom: 'Nora',
      nom: 'Rivière',
      role: 'FREELANCE',
    };
    const http = TestBed.inject(HttpTestingController);

    const loading = app.loadView();
    expect(app.currentView).toBe('my-missions');
    await new Promise((resolve) => setTimeout(resolve, 0));
    http.expectOne('/api/mes-missions/page?page=0&size=10').flush(apiPage([]));
    await loading;

    http.expectNone('/api/dashboard/kpi');
    http.expectNone('/api/projets');
    http.verify();
  });

  it('keeps project mutations and timesheet validation exclusive to the project manager', () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;

    app.user = {
      id: 1,
      email: 'admin@cdg.ma',
      prenom: 'Admin',
      nom: 'CDG',
      role: 'ADMIN',
    };
    app.currentView = 'projects';
    expect(app.canCreate).toBe(false);
    app.currentView = 'timesheets';
    expect(app.actionLabel({ statut: 'SOUMISE' })).toBe('Détails');
    expect(app.canConfirmPayment({ paiementId: 2, paiementStatut: 'EN_ATTENTE' })).toBe(false);

    app.user = {
      id: 2,
      email: 'chef@cdg.ma',
      prenom: 'Chef',
      nom: 'CDG',
      role: 'CHEF_PROJET',
    };
    app.currentView = 'projects';
    expect(app.canCreate).toBe(true);
    app.currentView = 'timesheets';
    expect(app.actionLabel({ statut: 'SOUMISE' })).toBe('Valider');
    expect(app.canConfirmPayment({ paiementId: 2, paiementStatut: 'EN_ATTENTE' })).toBe(true);
    expect(app.canConfirmPayment({ paiementId: 2, paiementStatut: 'PAYE' })).toBe(false);
  });

  it('filters timesheets by status', async () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    app.user = {
      id: 2,
      email: 'chef@cdg.ma',
      prenom: 'Chef',
      nom: 'CDG',
      role: 'CHEF_PROJET',
    };
    app.currentView = 'timesheets';
    const http = TestBed.inject(HttpTestingController);

    app.setTimesheetStatusFilter('SOUMISE');
    await new Promise((resolve) => setTimeout(resolve, 0));
    http
      .expectOne('/api/timesheets/page?page=0&size=10&statut=SOUMISE')
      .flush(apiPage([{ id: 10, statut: 'SOUMISE', semaineDebut: '2026-03-02' }]));
    await new Promise((resolve) => setTimeout(resolve, 0));
    http.expectOne('/api/paiements/by-timesheets?ids=10').flush([]);
    await new Promise((resolve) => setTimeout(resolve, 0));

    expect(app.rows).toHaveLength(1);
    expect(app.timesheetStatusFilter).toBe('SOUMISE');
    http.verify();
  });

  it('does not submit a timesheet when confirmation is cancelled', async () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    app.user = {
      id: 8,
      email: 'freelance@cdg.ma',
      prenom: 'Nora',
      nom: 'Rivière',
      role: 'FREELANCE',
    };
    app.currentView = 'timesheets';
    const http = TestBed.inject(HttpTestingController);
    const row = { id: 9, statut: 'BROUILLON' };

    const submission = app.submitSheet(row);
    await new Promise((resolve) => setTimeout(resolve, 0));

    const dialog = TestBed.inject(DialogService);
    expect(dialog.dialogComponentRefMap.size).toBe(1);
    http.expectNone('/api/timesheets/9/soumettre');

    [...dialog.dialogComponentRefMap.keys()][0].close();
    await new Promise((resolve) => setTimeout(resolve, 20));
    await submission;

    expect(row['statut']).toBe('BROUILLON');
    http.verify();
  });

  it('displays the daily threshold warning inside the timesheet dialog', async () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    app.user = { id: 8, email: 'freelance@cdg.ma', prenom: 'Nora', nom: 'CDG', role: 'FREELANCE' };
    app.currentView = 'timesheets';
    app.selectedSheet = { id: 9, statut: 'BROUILLON', semaineDebut: '2026-03-02' };
    app.taskOptions = [{ id: 7, titre: 'Tâche', projetNom: 'Projet' }];
    await TestBed.inject(Router).navigateByUrl('/dashboard');
    fixture.detectChanges();

    const http = TestBed.inject(HttpTestingController);
    const adding = app.addHours();
    await new Promise((resolve) => setTimeout(resolve, 0));
    const dialog = TestBed.inject(DialogService);
    [...dialog.dialogComponentRefMap.keys()][0].close({
      tacheId: 7,
      dateSaisie: '2026-03-02',
      heures: 9,
    });
    await new Promise((resolve) => setTimeout(resolve, 0));
    http
      .expectOne('/api/timesheets/9/lignes')
      .flush({ avertissement: '9 h dépasse votre seuil de 8 h' });
    await new Promise((resolve) => setTimeout(resolve, 0));
    http
      .expectOne('/api/timesheets/9')
      .flush({ id: 9, statut: 'BROUILLON', semaineDebut: '2026-03-02', lignes: [] });
    await new Promise((resolve) => setTimeout(resolve, 0));
    http.expectOne('/api/mes-missions?disponibles=true').flush([]);
    await adding;
    fixture.detectChanges();
    expect(document.querySelector('.p-dialog [role="alert"]')?.textContent).toContain(
      '9 h dépasse',
    );
    app.detailDialogVisible = false;
    http.verify();
  });

  it('associates the project manager payment action with its timesheet', async () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    app.user = {
      id: 2,
      email: 'chef@cdg.ma',
      prenom: 'Chef',
      nom: 'CDG',
      role: 'CHEF_PROJET',
    };
    app.currentView = 'timesheets';
    const http = TestBed.inject(HttpTestingController);

    const loading = app.loadView();
    await new Promise((resolve) => setTimeout(resolve, 0));
    http
      .expectOne('/api/timesheets/page?page=0&size=10')
      .flush(apiPage([{ id: 10, statut: 'VALIDEE', semaineDebut: '2026-03-02' }]));
    await new Promise((resolve) => setTimeout(resolve, 0));
    http.expectOne('/api/paiements/by-timesheets?ids=10')
      .flush([{ id: 20, timesheetId: 10, statut: 'EN_ATTENTE' }]);
    await loading;

    expect(app.rows[0]['paiementId']).toBe(20);
    expect(app.canConfirmPayment(app.rows[0])).toBe(true);
    http.verify();
  });

  it('separates PVs and payments into independently loaded menu views', async () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    app.user = { id: 2, email: 'chef@cdg.ma', prenom: 'Chef', nom: 'CDG', role: 'CHEF_PROJET' };
    await TestBed.inject(Router).navigateByUrl('/dashboard');
    fixture.detectChanges();
    const http = TestBed.inject(HttpTestingController);

    const pvLoad = app.selectView('pvs');
    http.expectOne('/api/pv/page?page=0&size=10').flush(apiPage([{ id: 1, numero: 'PV-001' }]));
    http.expectNone('/api/paiements');
    await pvLoad;
    fixture.detectChanges();

    const rendered = fixture.nativeElement as HTMLElement;
    expect(rendered.querySelector('nav')?.textContent).toContain('Procès-verbaux');
    expect(rendered.querySelector('nav')?.textContent).toContain('Paiements');
    expect(rendered.querySelector('main')?.textContent).toContain('PV-001');
    const download = vi.spyOn(app, 'downloadPv').mockResolvedValue();
    rendered
      .querySelector<HTMLButtonElement>('[aria-label="Télécharger le PDF du procès-verbal"]')!
      .click();
    expect(download).toHaveBeenCalledWith(expect.objectContaining({ id: 1 }));

    const paymentLoad = app.selectView('billing');
    expect(app.rows).toHaveLength(0);
    http.expectOne('/api/paiements/page?page=0&size=10')
      .flush(apiPage([{ id: 2, reference: 'REG-001', statut: 'EN_ATTENTE' }]));
    http.expectNone('/api/pv');
    await paymentLoad;
    fixture.detectChanges();

    expect(rendered.querySelector('main')?.textContent).toContain('REG-001');
    expect(rendered.querySelector('main')?.textContent).not.toContain('PV-001');
    expect(app.actionLabel(app.rows[0])).toBe('Marquer payé');
    http.verify();
  });

  it('keeps PV and payment menu entries hidden from freelancers', () => {
    const app = TestBed.createComponent(App).componentInstance;
    app.user = { id: 8, email: 'freelance@cdg.ma', prenom: 'Nora', nom: 'CDG', role: 'FREELANCE' };

    expect(app.visibleMenu.map((item) => item.id)).not.toContain('pvs');
    expect(app.visibleMenu.map((item) => item.id)).not.toContain('billing');
    expect(app.visibleMenu.map((item) => item.id)).toContain('my-pvs');
  });

  it.each([
    ['ADMIN', 'dashboard'],
    ['CHEF_PROJET', 'dashboard'],
    ['FREELANCE', 'my-missions'],
  ] as const)('opens the first accessible menu item when %s logs in', async (role, expected) => {
    const app = TestBed.createComponent(App).componentInstance;
    app.currentView = 'timesheets';
    app.user = { id: 1, email: 'user@cdg.ma', prenom: 'User', nom: 'CDG', role };
    const load = vi.spyOn(app, 'loadView').mockResolvedValue();

    app.onLandingAuthenticated();

    expect(app.currentView).toBe(expected);
    expect(app.currentView).toBe(app.visibleMenu[0].id);
    expect(load).toHaveBeenCalledOnce();
  });

  it('does not reuse or display a previous account’s unfinished view load', async () => {
    const app = TestBed.createComponent(App).componentInstance;
    const http = TestBed.inject(HttpTestingController);
    const load = vi.spyOn(app, 'loadView');
    app.user = { id: 1, email: 'first@cdg.ma', prenom: 'First', nom: 'CDG', role: 'CHEF_PROJET' };
    app.onLandingAuthenticated();
    const oldDashboard = http.expectOne('/api/dashboard/kpi');
    const oldProjects = http.expectOne('/api/projets');
    const oldLoad = load.mock.results[0].value;

    app.logout();
    app.user = { id: 2, email: 'second@cdg.ma', prenom: 'Second', nom: 'CDG', role: 'CHEF_PROJET' };
    app.onLandingAuthenticated();
    http.expectOne('/api/dashboard/kpi').flush({ projetsActifsCount: 2 });
    http.expectOne('/api/projets').flush([{ id: 2, nom: 'Nouveau compte' }]);
    await load.mock.results[1].value;

    oldDashboard.flush({ projetsActifsCount: 1 });
    oldProjects.flush([{ id: 1, nom: 'Ancien compte' }]);
    await oldLoad;
    expect(app.rows.map((row) => row['nom'])).toEqual(['Nouveau compte']);
    expect(app.dashboard?.['projetsActifsCount']).toBe(2);
    http.verify();
  });

  it('should display the dashboard after login data loads', async () => {
    const fixture = TestBed.createComponent(App);
    fixture.autoDetectChanges();
    const app = fixture.componentInstance;
    app.currentView = 'timesheets';
    const http = TestBed.inject(HttpTestingController);
    const router = TestBed.inject(Router);
    const loadViewSpy = vi.spyOn(app, 'loadView');

    const email = fixture.nativeElement.querySelector('#email') as HTMLInputElement;
    const password = fixture.nativeElement.querySelector('#password') as HTMLInputElement;
    email.value = 'admin@cdg.ma';
    email.dispatchEvent(new Event('input', { bubbles: true }));
    password.value = 'password123';
    password.dispatchEvent(new Event('input', { bubbles: true }));
    fixture.detectChanges();

    const loginButton = fixture.nativeElement.querySelector('.login-btn') as HTMLButtonElement;
    expect(loginButton.disabled).toBe(false);
    (fixture.nativeElement.querySelector('form') as HTMLFormElement).dispatchEvent(
      new Event('submit', { bubbles: true, cancelable: true }),
    );

    http.expectOne('/api/auth/login').flush({
      token: 'test-token',
      utilisateur: {
        id: 1,
        email: 'admin@cdg.ma',
        prenom: 'Ilyas',
        nom: 'BENLOUALI',
        role: 'ADMIN',
      },
    });

    await new Promise((resolve) => setTimeout(resolve, 0));
    http.expectOne('/api/dashboard/kpi').flush({ projetsActifsCount: 1 });
    http.expectOne('/api/projets').flush([{ id: 1, nom: 'Projet de démonstration' }]);
    await loadViewSpy.mock.results[0].value;
    await fixture.whenStable();

    const rendered = fixture.nativeElement as HTMLElement;
    expect(rendered.querySelector('.app-shell')).not.toBeNull();
    expect(app.currentView).toBe('dashboard');
    expect(rendered.textContent).toContain('Projet de démonstration');
    expect(router.url).toBe('/dashboard');
    http.expectOne('/api/timesheets?statut=VALIDEE').flush([]);
    http.verify();
  });

  it('does not request the admin activity chart for project managers', async () => {
    const fixture = TestBed.createComponent(App);
    const app = fixture.componentInstance;
    await TestBed.inject(Router).navigateByUrl('/dashboard');
    app.user = { id: 2, email: 'chef@cdg.ma', prenom: 'Chef', nom: 'CDG', role: 'CHEF_PROJET' };
    app.dashboard = { projetsActifsCount: 0 };
    fixture.detectChanges();

    expect((fixture.nativeElement as HTMLElement).querySelector('app-admin-dashboard')).toBeNull();
    TestBed.inject(HttpTestingController).expectNone('/api/timesheets?statut=VALIDEE');
  });
});
