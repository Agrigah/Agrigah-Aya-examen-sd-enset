import { useCallback, useEffect, useRef, useState } from 'react';
import type { FormEvent, ReactNode, CSSProperties } from 'react';
import { ArrowDownLeft, ArrowRight, ArrowUpRight, ArrowLeftRight, Ban, Building2, Check, CheckCheck, ChevronDown, ChevronRight, CircleHelp, Clock3, Copy, LayoutDashboard, LoaderCircle, Menu, MessageCircle, Plus, RefreshCw, Search, Send, ShieldCheck, Sparkles, Trash2, UserRound, UsersRound, Wallet, X, Zap } from 'lucide-react';
import { api, fullName, groupedRib, money, sourceAccounts, statusLabels, waitProjection } from './api';
import type { Beneficiary, ChatAnswer, PersonType, Transfer, TransferStatus, TransferType } from './api';

type Page = 'overview' | 'beneficiaries' | 'transfers' | 'assistant';
type Toast = { text: string; error?: boolean };
type ChatMessage = { role: 'user' | 'assistant'; text: string; tools?: string[] };
const pages: { id: Page; label: string; icon: typeof LayoutDashboard }[] = [
  { id: 'overview', label: 'Tableau de bord', icon: LayoutDashboard },
  { id: 'beneficiaries', label: 'Bénéficiaires', icon: UsersRound },
  { id: 'transfers', label: 'Virements', icon: ArrowLeftRight },
  { id: 'assistant', label: 'Assistant', icon: Sparkles },
];
const statuses: TransferStatus[] = ['PENDING', 'EXECUTED', 'REJECTED', 'CANCELED'];

function Logo() {
  return <div className="brand"><svg width="36" height="36" viewBox="0 0 64 64" aria-hidden="true"><rect width="64" height="64" rx="19" fill="currentColor"/><circle cx="41" cy="23" r="6.5" fill="#D9A84A"/><path d="M9 47c7-13 13-19 20-19 8 0 12 7 18 19z" fill="white"/><rect x="9" y="49" width="46" height="3.4" rx="1.7" fill="#FFFFFF80"/></svg><span>sahra<span className="brand-bank">bank</span><span className="brand-dot">.</span></span></div>;
}

function Modal({ title, subtitle, onClose, busy = false, children }: { title: string; subtitle?: string; onClose: () => void; busy?: boolean; children: ReactNode }) {
  const ref = useRef<HTMLDivElement>(null);
  useEffect(() => {
    const previous = document.activeElement as HTMLElement | null;
    const overflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    ref.current?.querySelector<HTMLElement>('input, select, button')?.focus();
    const key = (event: KeyboardEvent) => {
      if (event.key === 'Escape' && !busy) onClose();
      if (event.key === 'Tab') {
        const controls = ref.current?.querySelectorAll<HTMLElement>('button:not(:disabled), input:not(:disabled), select:not(:disabled), textarea:not(:disabled), [tabindex="0"]');
        if (!controls?.length) return;
        const first = controls[0], last = controls[controls.length - 1];
        if (event.shiftKey && document.activeElement === first) { event.preventDefault(); last.focus(); }
        if (!event.shiftKey && document.activeElement === last) { event.preventDefault(); first.focus(); }
      }
    };
    document.addEventListener('keydown', key);
    return () => { document.body.style.overflow = overflow; document.removeEventListener('keydown', key); previous?.focus(); };
  }, [busy, onClose]);
  return <div className="modal-backdrop" onMouseDown={event => { if (event.target === event.currentTarget && !busy) onClose(); }}>
    <div className="modal" ref={ref} role="dialog" aria-modal="true" aria-labelledby="modal-title">
      <div className="modal-heading"><div><h2 id="modal-title">{title}</h2>{subtitle && <p>{subtitle}</p>}</div><button className="icon-button" aria-label="Fermer" disabled={busy} onClick={onClose}><X size={20}/></button></div>
      {children}
    </div>
  </div>;
}

function StatusBadge({ status }: { status: TransferStatus }) { return <span className={`badge status-${status.toLowerCase()}`}><span/>{statusLabels[status]}</span>; }
function Avatar({ person, size = '' }: { person?: Beneficiary; size?: string }) { return <span className={`person-avatar ${person?.personType === 'LEGAL' ? 'legal' : ''} ${size}`}>{person?.personType === 'LEGAL' ? <Building2 size={18}/> : person ? `${person.firstName.charAt(0)}${person.lastName.charAt(0)}`.toUpperCase() : <UserRound size={17}/>}</span>; }
function Empty({ icon: Icon = ArrowLeftRight, title, text, action }: { icon?: typeof UsersRound; title: string; text: string; action?: ReactNode }) { return <div className="empty-state"><span className="empty-icon"><Icon size={28}/></span><h3>{title}</h3><p>{text}</p>{action}</div>; }

export default function App() {
  const [page, setPage] = useState<Page>('overview');
  const [beneficiaries, setBeneficiaries] = useState<Beneficiary[]>([]);
  const [transfers, setTransfers] = useState<Transfer[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [toast, setToast] = useState<Toast | null>(null);
  const [search, setSearch] = useState('');
  const [sidebar, setSidebar] = useState(false);
  const [modal, setModal] = useState<'beneficiary' | 'transfer' | 'about' | null>(null);
  const [prefill, setPrefill] = useState('');
  const [personFilter, setPersonFilter] = useState<PersonType | ''>('');
  const [statusFilter, setStatusFilter] = useState<TransferStatus | ''>('');
  const [busy, setBusy] = useState(false);
  const [formError, setFormError] = useState('');
  const [confirm, setConfirm] = useState<{ transfer: Transfer; target: Exclude<TransferStatus, 'PENDING'> } | null>(null);
  const notify = useCallback((text: string, isError = false) => setToast({ text, error: isError }), []);
  const refresh = useCallback(async () => {
    setLoading(true);
    try {
      const [people, payments] = await Promise.all([api<Beneficiary[]>('/beneficiaries'), api<Transfer[]>('/transfers')]);
      setBeneficiaries(people); setTransfers(payments); setError('');
    } catch (e) { setError(e instanceof Error ? e.message : 'Connexion aux services indisponible.'); }
    finally { setLoading(false); }
  }, []);
  useEffect(() => { void refresh(); }, [refresh]);
  useEffect(() => { if (!toast) return; const timer = setTimeout(() => setToast(null), 6000); return () => clearTimeout(timer); }, [toast]);

  const navigate = (next: Page) => { setPage(next); setSearch(''); setSidebar(false); };
  const open = (type: 'beneficiary' | 'transfer', beneficiaryId = '') => { setPrefill(beneficiaryId); setFormError(''); setModal(type); };
  const peopleById = new Map(beneficiaries.map(b => [b.id, b]));
  const pending = transfers.filter(t => t.status === 'PENDING');
  const executed = transfers.filter(t => t.status === 'EXECUTED');
  const query = search.toLocaleLowerCase('fr').trim();
  const visiblePeople = beneficiaries.filter(b => (!personFilter || b.personType === personFilter) && `${fullName(b)} ${b.rib}`.toLocaleLowerCase('fr').includes(query));
  const visibleTransfers = transfers.filter(t => (!statusFilter || t.status === statusFilter) && `${fullName(peopleById.get(t.beneficiaryId))} ${t.id} ${t.description} ${t.sourceRib}`.toLocaleLowerCase('fr').includes(query));

  async function createBeneficiary(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); setBusy(true); setFormError('');
    const data = new FormData(event.currentTarget);
    try {
      const receipt = await api<{ id: string }>('/beneficiaries', { method: 'POST', body: JSON.stringify(Object.fromEntries(data)) });
      const projected = await waitProjection(`/beneficiaries/${receipt.id}`);
      await refresh(); setModal(null); notify(projected ? 'Le bénéficiaire a été ajouté.' : 'Commande acceptée. La liste sera mise à jour sous peu.');
    } catch (e) { setFormError(e instanceof Error ? e.message : 'Création impossible.'); }
    finally { setBusy(false); }
  }

  async function createTransfer(event: FormEvent<HTMLFormElement>) {
    event.preventDefault(); setBusy(true); setFormError('');
    const data = Object.fromEntries(new FormData(event.currentTarget));
    try {
      const receipt = await api<{ id: string }>('/transfers', { method: 'POST', body: JSON.stringify({ ...data, amount: Number(data.amount) }) });
      const projected = await waitProjection(`/transfers/${receipt.id}`);
      await refresh(); setModal(null); navigate('transfers'); notify(projected ? 'Virement créé. Il est en attente de traitement.' : 'Commande acceptée. Le virement apparaîtra sous peu.');
    } catch (e) { setFormError(e instanceof Error ? e.message : 'Création impossible.'); }
    finally { setBusy(false); }
  }

  async function changeStatus() {
    if (!confirm) return;
    setBusy(true); setFormError('');
    const { transfer, target } = confirm;
    const action = { EXECUTED: 'execute', REJECTED: 'reject', CANCELED: 'cancel' }[target];
    try {
      await api(`/transfers/${transfer.id}/${action}`, { method: 'POST' });
      const projected = await waitProjection<Transfer>(`/transfers/${transfer.id}`, t => t.status === target);
      await refresh(); setConfirm(null); notify(projected ? `Virement ${statusLabels[target].toLowerCase()}.` : 'Changement accepté. Actualisation en cours.');
    } catch (e) { setFormError(e instanceof Error ? e.message : 'Opération impossible.'); }
    finally { setBusy(false); }
  }

  async function copy(text: string) { try { await navigator.clipboard.writeText(text); notify('RIB copié.'); } catch { notify('Copie indisponible dans ce navigateur.', true); } }

  function TransferTable({ items, compact = false }: { items: Transfer[]; compact?: boolean }) {
    if (!items.length) return <Empty title={query || statusFilter ? 'Aucun virement trouvé' : 'Votre prochain projet commence ici'} text={query || statusFilter ? 'Essayez un autre nom ou un autre filtre.' : 'Créez votre premier virement vers un bénéficiaire.'} action={!query && !statusFilter ? <button className="button secondary" onClick={() => open('transfer')}><Plus size={16}/>Créer un virement</button> : undefined}/>;
    return <div className="table-scroll"><table className="data-table"><thead><tr><th>Bénéficiaire</th><th>Date</th>{!compact && <th>Type</th>}<th className="align-right">Montant</th><th>Statut</th>{!compact && <th className="align-right">Actions</th>}</tr></thead><tbody>{items.map(t => <tr key={t.id}>
      <td><div className="person-cell"><Avatar person={peopleById.get(t.beneficiaryId)}/><div><strong>{fullName(peopleById.get(t.beneficiaryId))}</strong><span>{t.description || `Réf. ${t.id.slice(0, 8)}`}</span></div></div></td>
      <td><span className="date-cell">{new Date(t.date).toLocaleDateString('fr-FR', { day: '2-digit', month: 'short', year: 'numeric' })}</span></td>
      {!compact && <td><span className={`transfer-type ${t.type === 'INSTANT' ? 'instant' : ''}`}>{t.type === 'INSTANT' ? <Zap size={13}/> : <Clock3 size={13}/>} {t.type === 'INSTANT' ? 'Instantané' : 'Normal'}</span></td>}
      <td className="align-right"><strong className="amount">{money(t.amount)} <small>DH</small></strong></td><td><StatusBadge status={t.status}/></td>
      {!compact && <td className="align-right">{t.status === 'PENDING' ? <div className="row-actions"><button className="icon-button execute" title="Exécuter" aria-label={`Exécuter le virement ${t.id}`} onClick={() => { setFormError(''); setConfirm({ transfer: t, target: 'EXECUTED' }); }}><Check size={17}/></button><button className="icon-button reject" title="Rejeter" aria-label={`Rejeter le virement ${t.id}`} onClick={() => { setFormError(''); setConfirm({ transfer: t, target: 'REJECTED' }); }}><X size={17}/></button><button className="icon-button" title="Annuler" aria-label={`Annuler le virement ${t.id}`} onClick={() => { setFormError(''); setConfirm({ transfer: t, target: 'CANCELED' }); }}><Ban size={16}/></button></div> : <span className="terminal-label"><CheckCheck size={14}/>Terminé</span>}</td>}
    </tr>)}</tbody></table></div>;
  }

  return <div className="app-shell">
    {sidebar && <div className="sidebar-scrim" onClick={() => setSidebar(false)}/>}
    <aside className={`sidebar ${sidebar ? 'is-open' : ''}`}>
      <button className="brand-button" aria-label="Sahra Bank, tableau de bord" onClick={() => navigate('overview')}><Logo/></button>
      <div className="workspace-label">VOTRE ESPACE PERSONNEL</div>
      <nav aria-label="Navigation principale">{pages.map(({ id, label, icon: Icon }) => <button key={id} className={`nav-item ${page === id ? 'active' : ''}`} onClick={() => navigate(id)}><Icon size={20}/><span>{label}</span>{id === 'transfers' && pending.length > 0 && <span className="nav-count">{pending.length}</span>}{id === 'assistant' && <span className="new-tag">IA</span>}</button>)}</nav>
      <div className="sidebar-help"><span className="sidebar-help-icon"><Sparkles size={22}/></span><h3>Une question ?</h3><p>Votre assistant vous aide à retrouver vos opérations.</p><button onClick={() => navigate('assistant')}>Discuter avec l’assistant <ArrowUpRight size={16}/></button></div>
      <div className="sidebar-bottom"><span className="demo-dot"/> Environnement de démonstration<button className="icon-button" aria-label="À propos de cette application" onClick={() => setModal('about')}><CircleHelp size={17}/></button></div>
    </aside>

    <div className="main-shell"><header className="topbar"><div className="topbar-location"><button className="icon-button mobile-menu" aria-label="Ouvrir le menu" onClick={() => setSidebar(true)}><Menu size={23}/></button><span>Mon espace</span><ChevronRight size={14}/><strong>{pages.find(p => p.id === page)?.label}</strong></div><div className="topbar-right"><span className={`connection ${error ? 'offline' : ''}`}><i/>{error ? 'Connexion interrompue' : loading ? 'Actualisation' : 'Services connectés'}</span><div className="topbar-divider"/><button className="profile-button" onClick={() => setModal('about')}><span className="profile-avatar">AA</span><span><strong>Aya Agrigah</strong><small>Espace de démonstration</small></span><ChevronDown size={15}/></button></div></header>

      <main id="main-content"><div className="page-heading"><div><div className="eyebrow">{page === 'assistant' ? 'VOTRE ASSISTANT BANCAIRE' : 'BIENVENUE DANS VOTRE ESPACE'}</div><h1>{page === 'overview' ? 'Tout commence par une vue claire' : pages.find(p => p.id === page)?.label}<span className="heading-dot">.</span></h1><p>{page === 'overview' ? 'Suivez vos virements et gérez vos bénéficiaires, simplement.' : page === 'beneficiaries' ? 'Les personnes et entreprises à qui vous faites confiance.' : page === 'transfers' ? 'Gardez le fil de chaque mouvement.' : 'Vos opérations, expliquées en quelques mots. En lecture seule.'}</p></div><div className="page-actions">{page !== 'assistant' && <button className="icon-button refresh-button" aria-label="Actualiser les données" disabled={loading} onClick={() => void refresh()}><RefreshCw size={18} className={loading ? 'spinning' : ''}/></button>}{page === 'beneficiaries' ? <button className="button primary" onClick={() => open('beneficiary')}><Plus size={18}/>Ajouter un bénéficiaire</button> : page !== 'assistant' && <button className="button primary" onClick={() => open('transfer')}><Plus size={18}/>Nouveau virement</button>}</div></div>
      {error && <div className="error-banner" role="alert"><CircleHelp size={19}/><span>{error}</span><button onClick={() => void refresh()}>Réessayer</button></div>}

      {page === 'overview' && <>
        <section className="stats-grid" aria-label="Vue d’ensemble"><Stat label="Bénéficiaires" value={beneficiaries.length} icon={UsersRound} tone="blue" detail={`${beneficiaries.filter(b => b.personType === 'LEGAL').length} personne(s) morale(s)`} loading={loading}/><Stat label="Virements créés" value={transfers.length} icon={ArrowLeftRight} tone="purple" detail="Toutes vos opérations" loading={loading}/><Stat label="En attente" value={pending.length} icon={Clock3} tone="orange" detail={`${money(pending.reduce((sum, t) => sum + t.amount, 0))} DH à traiter`} loading={loading}/><Stat label="Virements exécutés" value={executed.length} icon={CheckCheck} tone="green" detail="Opérations terminées" loading={loading}/></section>
        <section className="hero-card"><div className="hero-main"><div className="hero-tag"><span/> VOTRE ACTIVITÉ EN UN CLIN D’ŒIL</div><h2>Vos projets avancent.<br/>Vos virements aussi.</h2><p>Un seul espace pour garder le contrôle<br className="desktop-only"/> sur vos opérations du quotidien.</p><button className="button hero-button" onClick={() => { setStatusFilter(''); navigate('transfers'); }}>Voir mes virements<ArrowRight size={17}/></button></div><div className="hero-summary"><div className="hero-summary-top"><span className="hero-wallet"><Wallet size={22}/></span><span>Montant total exécuté</span><ArrowUpRight size={18}/></div><div className="hero-amount">{loading && !transfers.length ? '—' : money(executed.reduce((sum, t) => sum + t.amount, 0))}<span>DH</span></div><div className="hero-summary-bottom"><span><span className="mini-dot"/>{executed.length} virement{executed.length > 1 ? 's' : ''} exécuté{executed.length > 1 ? 's' : ''}</span><span>Toutes périodes</span></div><div className="mini-bars" role="img" aria-label="Montants des douze derniers virements">{transfers.slice(0, 12).reverse().map(t => <span key={t.id} style={{ height: `${Math.max(3, t.amount / Math.max(1, ...transfers.slice(0, 12).map(v => v.amount)) * 100)}%` }}/>) }<i>{transfers.length ? "Vos derniers virements" : "Vos opérations, réunies ici"}</i></div></div></section>
        <div className="dashboard-grid"><section className="card recent-card"><div className="card-heading"><div><h2>Derniers virements</h2><p>Vos mouvements les plus récents</p></div><button className="text-button" onClick={() => { setStatusFilter(''); navigate('transfers'); }}>Tout voir <ArrowRight size={15}/></button></div>{loading && !transfers.length ? <div className="loading-state"><LoaderCircle className="spinning"/>Chargement de vos opérations…</div> : <TransferTable items={transfers.slice(0, 5)} compact/>}</section><section className="card distribution-card"><div className="card-heading"><div><h2>En un regard</h2><p>Répartition de vos virements</p></div><ArrowDownLeft size={19}/></div><Distribution transfers={transfers}/><div className="distribution-legend">{statuses.map(status => <div key={status}><span><i className={`legend-dot status-${status.toLowerCase()}`}/>{statusLabels[status]}</span><strong>{transfers.filter(t => t.status === status).length}</strong></div>)}</div></section></div>
        <section className="quick-banner"><div className="quick-banner-icon"><UsersRound size={23}/></div><div><h3>Un nouveau bénéficiaire ?</h3><p>Ajoutez ses coordonnées et préparez votre prochain virement.</p></div><button className="button secondary" onClick={() => open('beneficiary')}>Ajouter un bénéficiaire <ArrowRight size={15}/></button></section>
      </>}

      {page === 'beneficiaries' && <section className="card list-card"><div className="list-toolbar"><div className="filter-tabs" role="group" aria-label="Type de bénéficiaire">{([['', 'Tous'], ['PHYSICAL', 'Personnes physiques'], ['LEGAL', 'Personnes morales']] as const).map(([value, label]) => <button key={value} className={personFilter === value ? 'selected' : ''} onClick={() => setPersonFilter(value)}>{label}{value === '' && <span>{beneficiaries.length}</span>}</button>)}</div><SearchBox value={search} onChange={setSearch} placeholder="Rechercher un bénéficiaire…"/></div>{loading && !beneficiaries.length ? <div className="loading-state"><LoaderCircle className="spinning"/>Chargement des bénéficiaires…</div> : !visiblePeople.length ? <Empty icon={UsersRound} title={query || personFilter ? 'Aucun bénéficiaire trouvé' : 'Votre carnet de confiance'} text={query || personFilter ? 'Modifiez votre recherche ou le type de personne.' : 'Ajoutez un bénéficiaire pour effectuer votre premier virement.'} action={!query && !personFilter ? <button className="button primary" onClick={() => open('beneficiary')}><Plus size={16}/>Ajouter un bénéficiaire</button> : undefined}/> : <div className="table-scroll"><table className="data-table beneficiaries-table"><thead><tr><th>Bénéficiaire</th><th>Type de personne</th><th>Coordonnées bancaires</th><th className="align-right">Action</th></tr></thead><tbody>{visiblePeople.map(b => <tr key={b.id}><td><div className="person-cell"><Avatar person={b}/><div><strong>{fullName(b)}</strong><span>Réf. {b.id.slice(0, 8)}</span></div></div></td><td><span className={`person-type ${b.personType === 'LEGAL' ? 'legal' : ''}`}>{b.personType === 'LEGAL' ? <Building2 size={13}/> : <UserRound size={13}/>} {b.personType === 'LEGAL' ? 'Personne morale' : 'Personne physique'}</span></td><td><div className="rib-cell"><span>{groupedRib(b.rib)}</span><button className="icon-button" aria-label={`Copier le RIB de ${fullName(b)}`} onClick={() => void copy(b.rib)}><Copy size={14}/></button></div></td><td className="align-right"><button className="button small secondary" onClick={() => open('transfer', b.id)}>Faire un virement<ArrowUpRight size={14}/></button></td></tr>)}</tbody></table></div>}<div className="table-footer"><span>{visiblePeople.length} bénéficiaire{visiblePeople.length > 1 ? 's' : ''}</span><span><ShieldCheck size={14}/>RIB vérifiés à la création</span></div></section>}

      {page === 'transfers' && <><div className="transfer-summary"><div><span className="summary-icon"><ArrowLeftRight size={21}/></span><div><small>Volume total créé</small><strong>{money(transfers.reduce((sum, t) => sum + t.amount, 0))} <span>DH</span></strong></div></div><div><span className="summary-icon orange"><Clock3 size={21}/></span><div><small>En attente de traitement</small><strong>{pending.length} <span>virement{pending.length > 1 ? 's' : ''}</span></strong></div></div><p>Les virements terminés conservent<br/>leur statut de façon définitive.</p></div><section className="card list-card"><div className="list-toolbar"><div className="filter-tabs" role="group" aria-label="Statut du virement"><button className={!statusFilter ? 'selected' : ''} onClick={() => setStatusFilter('')}>Tous<span>{transfers.length}</span></button>{statuses.map(status => <button key={status} className={statusFilter === status ? 'selected' : ''} onClick={() => setStatusFilter(status)}>{statusLabels[status]}{status === 'PENDING' && pending.length > 0 && <span>{pending.length}</span>}</button>)}</div><SearchBox value={search} onChange={setSearch} placeholder="Nom, référence, description…"/></div>{loading && !transfers.length ? <div className="loading-state"><LoaderCircle className="spinning"/>Chargement de vos virements…</div> : <TransferTable items={visibleTransfers}/>}<div className="table-footer"><span>{visibleTransfers.length} opération{visibleTransfers.length > 1 ? 's' : ''}</span><span><Clock3 size={14}/>Montant minimum : 100,01 DH</span></div></section></>}

      {page === 'assistant' && <Chat notify={notify}/>}
      <footer className="footer"><span>© Aya Agrigah — Master SDIA</span><span>ENSET · Systèmes distribués agentiques<span className="footer-dot"/>POC pédagogique</span></footer>
      </main>
    </div>

    {toast && <div className={`toast ${toast.error ? 'toast-error' : ''}`} role="status">{toast.error ? <CircleHelp size={19}/> : <Check size={19}/>}<span>{toast.text}</span><button className="icon-button" onClick={() => setToast(null)} aria-label="Fermer la notification"><X size={16}/></button></div>}
    {modal === 'beneficiary' && <Modal title="Ajouter un bénéficiaire" subtitle="Ses coordonnées seront vérifiées avant l’ajout." onClose={() => setModal(null)} busy={busy}><form onSubmit={event => void createBeneficiary(event)}><div className="form-grid"><label>Prénom<input name="firstName" placeholder="Ex. Aya" required maxLength={100} autoComplete="given-name"/></label><label>Nom<input name="lastName" placeholder="Ex. Agrigah" required maxLength={100} autoComplete="family-name"/></label></div><label>Type de personne<select name="personType" defaultValue="PHYSICAL"><option value="PHYSICAL">Personne physique</option><option value="LEGAL">Personne morale</option></select></label><label>RIB marocain<input name="rib" placeholder="24 chiffres, sans espace" required inputMode="numeric" pattern="[0-9]{24}" minLength={24} maxLength={24}/><small>La clé de contrôle du RIB est vérifiée automatiquement.</small></label><div className="form-hint"><ShieldCheck size={17}/><span>Un même RIB ne peut être enregistré qu’une seule fois.</span></div>{formError && <div className="form-error" role="alert">{formError}</div>}<div className="modal-actions"><button type="button" className="button secondary" onClick={() => setModal(null)} disabled={busy}>Annuler</button><button type="submit" className="button primary" disabled={busy}>{busy ? <LoaderCircle size={17} className="spinning"/> : <Plus size={17}/>}Ajouter le bénéficiaire</button></div></form></Modal>}
    {modal === 'transfer' && <Modal title="Nouveau virement" subtitle="Préparez un virement vers l’un de vos bénéficiaires." onClose={() => setModal(null)} busy={busy}>{!beneficiaries.length ? <Empty icon={UsersRound} title="Ajoutez d’abord un bénéficiaire" text="Un bénéficiaire enregistré est nécessaire pour créer un virement." action={<button className="button primary" onClick={() => open('beneficiary')}><Plus size={16}/>Ajouter un bénéficiaire</button>}/> : <TransferForm beneficiaries={beneficiaries} prefill={prefill} busy={busy} error={formError} onSubmit={event => void createTransfer(event)} onClose={() => setModal(null)}/>}</Modal>}
    {confirm && <Modal title={`${{ EXECUTED: 'Exécuter', REJECTED: 'Rejeter', CANCELED: 'Annuler' }[confirm.target]} ce virement ?`} subtitle="Ce changement de statut est définitif." onClose={() => setConfirm(null)} busy={busy}><div className="confirmation-details"><span>{fullName(peopleById.get(confirm.transfer.beneficiaryId))}</span><strong>{money(confirm.transfer.amount)} DH</strong><div><StatusBadge status="PENDING"/><ArrowRight size={17}/><StatusBadge status={confirm.target}/></div></div>{formError && <div className="form-error" role="alert">{formError}</div>}<div className="modal-actions"><button className="button secondary" disabled={busy} onClick={() => setConfirm(null)}>Retour</button><button className="button primary" disabled={busy} onClick={() => void changeStatus()}>{busy && <LoaderCircle size={17} className="spinning"/>}Confirmer</button></div></Modal>}
    {modal === 'about' && <Modal title="Sahra Bank" subtitle="Une preuve de concept, réalisée à l’ENSET." onClose={() => setModal(null)}><div className="about-content"><Logo/><p><strong>Aya Agrigah</strong><br/>Master SDIA · ENSET · UH2C</p><p>Examen Systèmes Distribués Agentiques<br/>Pr. Mohamed YOUSSFI</p><div className="form-hint"><CircleHelp size={18}/><span>Environnement pédagogique. Les comptes et soldes sont simulés ; aucune opération bancaire réelle n’est réalisée.</span></div></div></Modal>}
  </div>;
}

function Stat({ label, value, icon: Icon, tone, detail, loading }: { label: string; value: number; icon: typeof UsersRound; tone: string; detail: string; loading: boolean }) { return <div className="stat-card"><div className="stat-top"><span>{label}</span><span className={`stat-icon ${tone}`}><Icon size={19}/></span></div><strong>{loading && value === 0 ? '—' : value.toString().padStart(2, '0')}</strong><p>{detail}</p></div>; }
function SearchBox({ value, onChange, placeholder }: { value: string; onChange: (value: string) => void; placeholder: string }) { return <label className="search-box"><Search size={17}/><input aria-label={placeholder} placeholder={placeholder} value={value} onChange={event => onChange(event.target.value)}/>{value && <button className="icon-button" onClick={() => onChange('')} aria-label="Effacer la recherche"><X size={14}/></button>}</label>; }
function Distribution({ transfers }: { transfers: Transfer[] }) {
  let stop = 0;
  const segments = statuses.map(status => { const begin = stop; stop += transfers.filter(t => t.status === status).length / Math.max(1, transfers.length) * 100; return `var(--status-${status.toLowerCase()}) ${begin}% ${stop}%`; });
  return <div className="donut-wrap"><div className="donut" role="img" aria-label={`${transfers.length} virements, ${statuses.map(s => `${transfers.filter(t => t.status === s).length} ${statusLabels[s]}`).join(', ')}`} style={{ background: transfers.length ? `conic-gradient(${segments.join(',')})` : 'var(--border)' } as CSSProperties}><div><strong>{transfers.length.toString().padStart(2, '0')}</strong><span>virements</span></div></div></div>;
}

function TransferForm({ beneficiaries, prefill, busy, error, onSubmit, onClose }: { beneficiaries: Beneficiary[]; prefill: string; busy: boolean; error: string; onSubmit: (event: FormEvent<HTMLFormElement>) => void; onClose: () => void }) {
  const [source, setSource] = useState(sourceAccounts[0].rib);
  const account = sourceAccounts.find(a => a.rib === source);
  return <form onSubmit={onSubmit}><label>Bénéficiaire<select name="beneficiaryId" defaultValue={prefill || beneficiaries[0].id} required>{beneficiaries.map(b => <option key={b.id} value={b.id}>{fullName(b)} · {b.rib.slice(-4)}</option>)}</select></label><label>Compte à débiter<select name="sourceRib" value={source} onChange={event => setSource(event.target.value)}>{sourceAccounts.map(a => <option key={a.rib} value={a.rib}>{a.label} · •• {a.rib.slice(-4)}</option>)}</select><small>Solde simulé disponible : <strong>{money(account?.balance ?? 0)} DH</strong></small></label><div className="form-grid"><label>Montant (DH)<input type="number" name="amount" placeholder="250,00" min="100.01" step="0.01" max="999999999999.99" required inputMode="decimal"/></label><label>Type de virement<select name="type" defaultValue={'NORMAL' satisfies TransferType}><option value="NORMAL">Normal</option><option value="INSTANT">Instantané</option></select></label></div><label>Description <span className="optional">(facultatif)</span><textarea name="description" placeholder="Ex. Règlement de facture" maxLength={280} rows={2}/></label><div className="form-hint"><Clock3 size={17}/><span>Le montant doit dépasser 100 DH. Le virement sera créé en attente de traitement.</span></div>{error && <div className="form-error" role="alert">{error}</div>}<div className="modal-actions"><button type="button" className="button secondary" disabled={busy} onClick={onClose}>Annuler</button><button type="submit" className="button primary" disabled={busy}>{busy ? <LoaderCircle size={17} className="spinning"/> : <ArrowUpRight size={17}/>}Créer le virement</button></div></form>;
}

function renderAnswer(text: string) { return text.split(/(\*\*[^*]+\*\*|`[^`]+`)/g).map((part, index) => part.startsWith('**') ? <strong key={index}>{part.slice(2, -2)}</strong> : part.startsWith('`') ? <code key={index}>{part.slice(1, -1)}</code> : part); }
function Chat({ notify }: { notify: (message: string, error?: boolean) => void }) {
  const [messages, setMessages] = useState<ChatMessage[]>(() => { try { return JSON.parse(sessionStorage.getItem('sahra-chat-messages') || '[]'); } catch { return []; } });
  const [sessionId, setSessionId] = useState(() => { const stored = sessionStorage.getItem('sahra-chat-session'); return stored && /^[a-f0-9-]{36}$/i.test(stored) ? stored : crypto.randomUUID(); });
  const [input, setInput] = useState('');
  const [sending, setSending] = useState(false);
  const [chatError, setChatError] = useState('');
  const end = useRef<HTMLDivElement>(null);
  useEffect(() => { sessionStorage.setItem('sahra-chat-session', sessionId); sessionStorage.setItem('sahra-chat-messages', JSON.stringify(messages.slice(-20))); end.current?.scrollIntoView({ behavior: 'smooth', block: 'nearest' }); }, [messages, sessionId]);
  async function send(message: string) {
    if (!message.trim() || sending) return;
    setSending(true); setChatError(''); setInput('');
    setMessages(old => [...old, { role: 'user', text: message }]);
    try { const response = await api<ChatAnswer>('/chat', { method: 'POST', body: JSON.stringify({ sessionId, message }) }); setSessionId(response.sessionId); setMessages(old => [...old, { role: 'assistant', text: response.answer, tools: response.toolsUsed }]); }
    catch (e) { setChatError(e instanceof Error ? e.message : 'L’assistant est indisponible.'); setInput(message); }
    finally { setSending(false); end.current?.scrollIntoView({ behavior: 'smooth', block: 'nearest' }); }
  }
  async function reset() { if (sending) return; try { await api(`/chat/${sessionId}`, { method: 'DELETE' }); setMessages([]); setSessionId(crypto.randomUUID()); setChatError(''); notify('Nouvelle conversation démarrée.'); } catch (e) { notify(e instanceof Error ? e.message : 'Réinitialisation impossible.', true); } }
  return <section className="card chat-card"><div className="chat-heading"><div className="chat-title"><span className="assistant-avatar"><Sparkles size={20}/></span><div><h2>Sahra Assistant<span>Gemini</span></h2><p><span className="mini-dot"/>Consultation de vos opérations</p></div></div><div className="chat-controls"><span className="read-only"><ShieldCheck size={13}/>Lecture seule</span><button className="icon-button" title="Nouvelle conversation" aria-label="Nouvelle conversation" disabled={sending} onClick={() => void reset()}><Trash2 size={17}/></button></div></div><div className="chat-messages" aria-live="polite">{!messages.length && <div className="chat-welcome"><span className="chat-welcome-symbol"><Sparkles size={32}/></span><div className="eyebrow">UN PEU PLUS DE CLARTÉ</div><h2>Comment puis-je vous aider ?</h2><p>Retrouvez un bénéficiaire, vérifiez un statut<br/>ou faites le point sur vos virements.</p><div className="chat-suggestions">{['Quels sont mes virements en attente ?', 'Liste mes bénéficiaires personnes morales.', 'Résume mes virements exécutés.'].map((suggestion, i) => <button key={suggestion} onClick={() => void send(suggestion)} disabled={sending}>{i === 0 ? <Clock3 size={17}/> : i === 1 ? <Building2 size={17}/> : <ArrowLeftRight size={17}/>}<span>{suggestion}</span><ArrowUpRight size={15}/></button>)}</div></div>}{messages.map((message, index) => <div key={index} className={`chat-message ${message.role}`}><span className={message.role === 'assistant' ? 'assistant-avatar' : 'profile-avatar'}>{message.role === 'assistant' ? <Sparkles size={17}/> : 'AA'}</span><div className="message-content"><span className="message-author">{message.role === 'assistant' ? 'Sahra Assistant' : 'Vous'}</span><div className="message-bubble">{renderAnswer(message.text)}</div>{message.tools?.length ? <div className="message-sources"><CheckCheck size={12}/>Données consultées : {[...new Set(message.tools.map(tool => tool.toLowerCase().includes('beneficiar') ? 'bénéficiaires' : 'virements'))].join(', ')}</div> : null}</div></div>)}{sending && <div className="chat-message assistant"><span className="assistant-avatar"><Sparkles size={17}/></span><div className="typing"><i/><i/><i/><span>Consultation de vos données…</span></div></div>}{chatError && <div className="form-error" role="alert">{chatError}</div>}<div ref={end}/></div><form className="chat-input-area" onSubmit={event => { event.preventDefault(); void send(input); }}><div className="chat-input"><MessageCircle size={20}/><input aria-label="Votre message" placeholder="Posez une question sur vos opérations…" value={input} onChange={event => setInput(event.target.value)} maxLength={4000} disabled={sending}/><button type="submit" aria-label="Envoyer le message" disabled={sending || !input.trim()}>{sending ? <LoaderCircle size={19} className="spinning"/> : <Send size={19}/>}</button></div><p><ShieldCheck size={12}/>L’assistant consulte vos données et ne peut pas modifier vos opérations.</p></form></section>;
}
