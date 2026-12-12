import { afterEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { FestivalsPage } from './FestivalsPage';

afterEach(()=>{cleanup();sessionStorage.clear();vi.restoreAllMocks();});

describe('FestivalsPage',()=>{
  it('creates, edits and deletes persisted events through the authenticated API',async()=>{
    sessionStorage.setItem('smartstock.accessToken','token');
    let event:Record<string,unknown>|null=null;
    const fetchMock=vi.fn(async(_url:RequestInfo|URL,init?:RequestInit)=>{
      const method=init?.method??'GET';
      if(method==='POST'||method==='PUT') event={...(JSON.parse(String(init?.body))),id:1,createdAt:'2026-01-01T00:00:00Z',updatedAt:'2026-01-01T00:00:00Z'};
      if(method==='DELETE')event=null;
      return {ok:true,status:200,json:async()=>method==='DELETE'?null:event?[event]:[]} as Response;
    });
    vi.stubGlobal('fetch',fetchMock);render(<MemoryRouter><FestivalsPage/></MemoryRouter>);
    fireEvent.change(await screen.findByLabelText('Event name'),{target:{value:'Diwali'}});
    fireEvent.change(screen.getByLabelText('Start date'),{target:{value:'2027-10-10'}});
    fireEvent.change(screen.getByLabelText('End date'),{target:{value:'2027-10-12'}});
    fireEvent.click(screen.getByRole('button',{name:'Add event'}));
    expect(await screen.findByText('Diwali')).toBeInTheDocument();
    expect(fetchMock.mock.calls.some(([,init])=>init?.method==='POST')).toBe(true);
    fireEvent.click(screen.getByRole('button',{name:'Edit'}));
    fireEvent.change(screen.getByLabelText('Event name'),{target:{value:'Deepavali'}});
    fireEvent.click(screen.getByRole('button',{name:'Save event'}));
    expect(await screen.findByText('Deepavali')).toBeInTheDocument();
    vi.stubGlobal('confirm',()=>true);
    fireEvent.click(screen.getByRole('button',{name:'Delete'}));
    await waitFor(()=>expect(screen.getByText('No festival events saved yet.')).toBeInTheDocument());
    expect(fetchMock.mock.calls.some(([,init])=>init?.method==='PUT')).toBe(true);
    expect(fetchMock.mock.calls.some(([,init])=>init?.method==='DELETE')).toBe(true);
  });
});
