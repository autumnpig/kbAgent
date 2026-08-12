package com.kbagent.rag;

import java.util.*;

final class ChineseTerms {
    private static final Map<String,List<String>> SYNONYMS=Map.of(
            "滑坡",List.of("滑动","坡体变形"),"崩塌",List.of("落石","危岩"),"泥石流",List.of("山洪","沟谷洪流"),
            "裂缝",List.of("裂隙","开裂"),"降雨",List.of("雨量","暴雨"),"疏散",List.of("撤离","转移"));
    static List<String> expand(String query){LinkedHashSet<String> result=new LinkedHashSet<>(SparseSearchService.tokens(query));for(var e:SYNONYMS.entrySet())if(query.contains(e.getKey())||e.getValue().stream().anyMatch(query::contains)){result.addAll(SparseSearchService.tokens(e.getKey()));e.getValue().forEach(v->result.addAll(SparseSearchService.tokens(v)));}return List.copyOf(result);}
    private ChineseTerms(){}
}
