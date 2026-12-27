package waybill.page;

import waybill.domain.ParcelView;
import waybill.eta.EtaRange;

public interface PageRenderer {
    String render(ParcelView parcel, EtaRange eta);
}
