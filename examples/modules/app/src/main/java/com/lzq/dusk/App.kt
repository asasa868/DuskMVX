package com.lzq.dusk


import com.lzq.dawn.base.app.BaseApplication
import com.example.main_compose.content.ContentDemoDependencies
import com.example.main_compose.content.ContentListViewModel
import com.lzq.dusk.content.BannerContentRepository



/**
 * @projectName com.lzq.dusk
 * @author Lzq
 * @date : Created by Lzq on 2023/12/25 09:50
 * @version
 * @description:
 */
class App : BaseApplication(), ContentDemoDependencies {
    override fun contentViewModelFactory() = ContentListViewModel.factory(BannerContentRepository())


}
