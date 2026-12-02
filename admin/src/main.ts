import { bootstrapApplication } from '@angular/platform-browser';
import { provideHttpClient } from '@angular/common/http';
import { provideServiceWorker } from '@angular/service-worker';
import { SESSION_KEY } from '../../shared/api';
import { Admin } from './admin';

bootstrapApplication(Admin, {
  providers: [provideHttpClient(),provideServiceWorker('ngsw-worker.js', { registrationStrategy:'registerWhenStable:30000' }),
    { provide:SESSION_KEY,useValue:'vira-rua-admin-v1' }]
}).catch(console.error);
