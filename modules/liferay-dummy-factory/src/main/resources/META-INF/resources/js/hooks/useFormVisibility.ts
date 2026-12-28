import {createContext, useContext} from 'react';

export const FormVisibilityContext = createContext(true);

export function useFormVisibility() {
	return useContext(FormVisibilityContext);
}
