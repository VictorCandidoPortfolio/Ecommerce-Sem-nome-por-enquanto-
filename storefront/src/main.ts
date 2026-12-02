import { provideClientHydration, withNoHttpTransferCache } from '@angular/platform-browser';
import { Component } from '@angular/core';
import { provideHttpClient, withFetch } from '@angular/common/http';
import { provideRouter, RouterOutlet, withInMemoryScrolling } from '@angular/router';
import { SESSION_KEY } from '../../shared/api';
import { Store } from './store';

@Component({ selector: 'vr-root', imports: [RouterOutlet], template: '<router-outlet />' })
export class Root {}

export const config = {
  providers: [
    provideHttpClient(withFetch()),
    provideClientHydration(withNoHttpTransferCache()),
    provideRouter([
      { path: '', component: Store },
      { path: 'produto/:slug', component: Store },
      { path: '**', redirectTo: '' }
    ], withInMemoryScrolling({ scrollPositionRestoration: 'enabled', anchorScrolling: 'enabled' })),
    { provide: SESSION_KEY, useValue: 'vira-rua-store-v1' }
  ]
};
