export const API_ERROR_MESSAGES: Record<string, string> = {
  MISMA_CUENTA: 'La cuenta de destino debe ser diferente a la cuenta de origen.',
  CUENTA_ORIGEN_NO_DISPONIBLE: 'La cuenta de origen no está disponible.',
  CUENTA_DESTINO_NO_DISPONIBLE: 'La cuenta de destino no está disponible.',
  SALDO_INSUFICIENTE: 'El saldo de la cuenta de origen no es suficiente.',
  LIMITE_DIARIO_EXCEDIDO: 'La transferencia supera tu límite diario de $ 5.000.000.',
  DATOS_INVALIDOS: 'Revisa los campos marcados.',
  NO_AUTENTICADO: 'Tu sesión no es válida. Vuelve a ingresar.',
  CUENTA_NO_AUTORIZADA: 'La cuenta de origen no pertenece a tu sesión.',
  IDEMPOTENCIA_CONFLICTO: 'Esta transferencia ya se envió con otros datos. Revisa el historial antes de intentarlo de nuevo.',
};

export const NO_RESPONSE_MESSAGE =
  'No obtuvimos respuesta del banco. Puedes intentarlo de nuevo: la transferencia no se aplicará dos veces.';

export const UNEXPECTED_ERROR_MESSAGE = 'No fue posible procesar la transferencia. Intenta de nuevo más tarde.';

export const FIELD_ERROR_MESSAGES: Record<string, string> = {
  sourceAccount: 'Selecciona una cuenta de origen válida.',
  destinationAccount: 'Ingresa una cuenta de destino de 10 dígitos.',
  amount: 'Ingresa un monto entre $ 1.000 y $ 3.000.000.',
  description: 'Usa máximo 60 caracteres, sin saltos de línea ni tabulaciones.',
};

export const STATUS_LABELS: Record<string, string> = {
  APLICADA: 'Aplicada',
  RECHAZADA: 'Rechazada',
};
