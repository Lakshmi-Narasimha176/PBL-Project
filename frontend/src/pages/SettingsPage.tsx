import { useEffect, useState } from 'react';
import type { FormEvent } from 'react';
import { detectShopLocation, getShopProfile, updateShopProfile } from '../api/client';
import type { ShopProfile, ShopProfileRequest } from '../api/client';

function editableProfile(profile: ShopProfile): ShopProfileRequest {
  return {
    shopName: profile.shopName,
    ownerName: profile.ownerName,
    phoneNumber: profile.phoneNumber ?? '',
    emailAddress: profile.emailAddress,
    shopCategory: profile.shopCategory ?? '',
    fullAddress: profile.fullAddress,
    city: profile.city ?? '',
    state: profile.state ?? '',
    pinCode: profile.pinCode ?? '',
    marketArea: profile.marketArea ?? '',
    timezone: profile.timezone || 'Asia/Kolkata',
  };
}

export function SettingsPage() {
  const [profile, setProfile] = useState<ShopProfile | null>(null);
  const [draft, setDraft] = useState<ShopProfileRequest | null>(null);
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');
  const [success, setSuccess] = useState('');
  const [detecting, setDetecting] = useState(false);

  useEffect(() => {
    const controller = new AbortController();
    getShopProfile(controller.signal)
      .then((loaded) => {
        setProfile(loaded);
        setDraft(editableProfile(loaded));
      })
      .catch((reason: unknown) => {
        if (!controller.signal.aborted) {
          setError(reason instanceof Error ? reason.message : 'Shop profile could not be loaded.');
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) setLoading(false);
      });
    return () => controller.abort();
  }, []);

  const dirty = profile !== null && draft !== null
    && JSON.stringify(draft) !== JSON.stringify(editableProfile(profile));

  function updateField<K extends keyof ShopProfileRequest>(field: K, value: ShopProfileRequest[K]) {
    setDraft((current) => current ? { ...current, [field]: value } : current);
    setError('');
    setSuccess('');
  }

  async function reload() {
    if (dirty || saving) return;
    setLoading(true);
    setError('');
    setSuccess('');
    try {
      const loaded = await getShopProfile();
      setProfile(loaded);
      setDraft(editableProfile(loaded));
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Shop profile could not be refreshed.');
    } finally {
      setLoading(false);
    }
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!draft) return;
    if (!draft.shopName.trim() || !draft.ownerName.trim() || !draft.fullAddress.trim()
      || !draft.city.trim() || !draft.state.trim()
      || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(draft.emailAddress.trim())
      || !/^(\+91[- ]?)?[6-9]\d{9}$/.test(draft.phoneNumber.trim())
      || !/^[1-9]\d{5}$/.test(draft.pinCode.trim())) {
      setError('Enter valid shop details, an Indian mobile number, email address, and six-digit PIN code.');
      return;
    }
    setSaving(true);
    setError('');
    setSuccess('');
    try {
      const saved = await updateShopProfile(draft);
      setProfile(saved);
      setDraft(editableProfile(saved));
      sessionStorage.setItem('smartstock.shopName', saved.shopName);
      window.dispatchEvent(new Event('smartstock:profile-updated'));
      setSuccess('Shop profile saved to your account.');
    } catch (reason) {
      setError(reason instanceof Error ? reason.message : 'Shop profile could not be saved.');
    } finally {
      setSaving(false);
    }
  }

  async function detectLocation() {
    setDetecting(true); setError('');
    try { const detected=await detectShopLocation(); setProfile(detected); setDraft(editableProfile(detected)); setSuccess('Detected locality saved. You can correct it below.'); }
    catch(reason) { setError(reason instanceof Error?reason.message:'Location could not be detected.'); }
    finally { setDetecting(false); }
  }

  return (
    <div className="workspace">
      <div className="page-heading">
        <div>
          <p className="eyebrow">Account settings</p>
          <h1>Shop profile</h1>
          <p className="intro">Update the business details saved to your shop account.</p>
        </div>
        <button className="button button-secondary" type="button" onClick={reload}
          disabled={loading || saving || dirty}>
          Reload saved profile
        </button>
      </div>
      {loading && <div className="loading-panel" role="status">Loading saved shop profile…</div>}
      {error && <div className="notice notice-error" role="alert">{error}</div>}
      {success && <div className="notice notice-success" role="status">{success}</div>}
      {draft && (
        <form className="panel stack-form settings-form" onSubmit={submit}>
          <div className="section-heading">
            <div><h2>Business details</h2><p>Changes are persisted by the authenticated backend.</p></div>
          </div>
          <div className="form-grid">
            <label>
              Shop name
              <input required maxLength={150} value={draft.shopName}
                onChange={(event) => updateField('shopName', event.target.value)} />
            </label>
            <label>
              Owner name
              <input required maxLength={150} value={draft.ownerName}
                onChange={(event) => updateField('ownerName', event.target.value)} />
            </label>
            <label>
              Phone number
              <input required inputMode="tel" maxLength={16}
                pattern="(\+91[- ]?)?[6-9][0-9]{9}" value={draft.phoneNumber}
                onChange={(event) => updateField('phoneNumber', event.target.value)} />
            </label>
            <label>
              Owner email
              <input required type="email" autoComplete="email" maxLength={254}
                value={draft.emailAddress}
                onChange={(event) => updateField('emailAddress', event.target.value)} />
            </label>
            <label>
              Shop category
              <input maxLength={150} value={draft.shopCategory}
                onChange={(event) => updateField('shopCategory', event.target.value)} />
            </label>
            <label className="field-wide">
              Full address
              <input required maxLength={255} value={draft.fullAddress}
                onChange={(event) => updateField('fullAddress', event.target.value)} />
            </label>
            <label>
              City
              <input required maxLength={100} value={draft.city}
                onChange={(event) => updateField('city', event.target.value)} />
            </label>
            <label>
              State
              <input required maxLength={100} value={draft.state}
                onChange={(event) => updateField('state', event.target.value)} />
            </label>
            <label>
              PIN code
              <input required inputMode="numeric" maxLength={6} pattern="[1-9][0-9]{5}"
                value={draft.pinCode}
                onChange={(event) => updateField('pinCode', event.target.value)} />
            </label>
            <label>
              Market area
              <input maxLength={120} placeholder="e.g. Sarjapur" value={draft.marketArea}
                onChange={(event) => updateField('marketArea', event.target.value)} />
            </label>
            <label>
              Shop timezone
              <select value={draft.timezone} onChange={(event) => updateField('timezone', event.target.value)}>
                <option value="Asia/Kolkata">India Standard Time (Asia/Kolkata)</option>
                <option value="UTC">UTC</option>
              </select>
            </label>
          </div>
          <div className="form-actions"><button type="button" className="button button-secondary" disabled={detecting || saving} onClick={()=>void detectLocation()}>{detecting?'Detecting…':'Detect locality from address'}</button><span className="field-hint">Lookup uses OpenStreetMap Nominatim with a cached, user-triggered request. Attribution: © OpenStreetMap contributors.</span></div>
          <p className="field-hint">Changing the owner email changes the address used to sign in.</p>
          <div className="form-actions">
            <button className="button button-secondary" type="button"
              onClick={() => profile && setDraft(editableProfile(profile))}
              disabled={!dirty || saving}>
              Discard changes
            </button>
            <button className="button button-primary" type="submit"
              disabled={!dirty || saving || loading}>
              {saving ? 'Saving…' : 'Save shop profile'}
            </button>
          </div>
        </form>
      )}
    </div>
  );
}
