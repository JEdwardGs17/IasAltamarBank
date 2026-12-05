import { TestBed } from '@angular/core/testing';
import { MaskedAccountPipe } from './masked-account.pipe';

describe('MaskedAccountPipe', () => {
  const pipe = () => TestBed.runInInjectionContext(() => new MaskedAccountPipe());

  it('masks third-party accounts leaving the last four digits', () => {
    expect(pipe().transform('4570033307')).toBe('XXXXXX3307');
  });

  it('shows the client own accounts in full', () => {
    expect(pipe().transform('4570026134')).toBe('4570026134');
  });

  it('keeps an account already masked by the server', () => {
    expect(pipe().transform('XXXXXX3307')).toBe('XXXXXX3307');
  });
});
