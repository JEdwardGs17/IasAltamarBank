export interface InvalidField {
  field: string;
  message: string;
}

export interface ApiError {
  code: string;
  message: string;
  fields: InvalidField[];
}
