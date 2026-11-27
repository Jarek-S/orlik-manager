import type { CodegenConfig } from '@graphql-codegen/cli';

/**
 * TypeScript types from the backend's schema files (schema-first: the .graphqls files are the contract) and typed
 * documents for the operations in src/app. Output is generated, not committed: `npm run codegen` (runs before
 * start, build and test) — like generated sources in Maven.
 */
const config: CodegenConfig = {
  schema: '../backend/src/main/resources/graphql/*.graphqls',
  documents: 'src/app/**/*.graphql',
  generates: {
    'src/app/core/graphql/generated.ts': {
      plugins: ['typescript', 'typescript-operations', 'typed-document-node'],
      config: {
        strictScalars: true,
        scalars: { UUID: 'string' },
        enumsAsTypes: true,
        useTypeImports: true,
        avoidOptionals: { field: true },
      },
    },
  },
};

export default config;
