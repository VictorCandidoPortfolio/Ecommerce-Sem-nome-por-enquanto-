import { mergeApplicationConfig, type ApplicationConfig } from '@angular/core';
import { bootstrapApplication, type BootstrapContext } from '@angular/platform-browser';
import { provideServerRendering, RenderMode, withRoutes } from '@angular/ssr';
import { API_ORIGIN } from '../../shared/api';
import { Root, config } from './main';

const serverConfig: ApplicationConfig = {
  providers: [
    provideServerRendering(withRoutes([{ path: '**', renderMode: RenderMode.Server }])),
    { provide: API_ORIGIN, useFactory: () => process.env['API_ORIGIN'] ?? 'http://127.0.0.1:8082' }
  ]
};
export default (context: BootstrapContext) => bootstrapApplication(Root, mergeApplicationConfig(config, serverConfig), context);
