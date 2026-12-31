import { useAuth } from '../context/AuthContext';
import { useStored } from './useStored';

/** Cart items: { productId, sellerId, quantity }. Prices are always read fresh from the API. */
export function useCart() {
  const { auth } = useAuth();
  const [items, setItems] = useStored(`farmkart_cart_${auth?.userId}`, []);
  return {
    items,
    add: (product, quantity) =>
      setItems((list) => [
        ...list.filter((i) => i.productId !== product.id),
        { productId: product.id, sellerId: product.sellerId, quantity },
      ]),
    remove: (...ids) => setItems((list) => list.filter((i) => !ids.includes(i.productId))),
  };
}
