package tk.vhhg.choredebt.div.page

import divkit.dsl.*
import divkit.dsl.core.expression
import divkit.dsl.scope.DivScope
import tk.vhhg.choredebt.div.template.personChip
import tk.vhhg.choredebt.div.template.sectionHeader
import tk.vhhg.choredebt.model.Person
import tk.vhhg.choredebt.model.PersonId
import tk.vhhg.choredebt.service.GetGroupPasswordService
import tk.vhhg.choredebt.service.GetGroupService

internal fun DivScope.ProfilePage(
    user: Pair<String, PersonId>,
    getGroupService: GetGroupService,
    getGroupPasswordService: GetGroupPasswordService,
): Div = container(
    id = "profilePage",
    orientation = vertical,
    items = listOf(
        
        text(
            text = "Profile",
            fontSize = 48,
            fontWeight = bold,
            alignmentHorizontal = center,
            width = matchParentSize(),
            paddings = edgeInsets(top = 16, bottom = 32)
        ),
        text(
            text = "Username: ${user.first}",
            fontSize = 32,
            alignmentHorizontal = center,
            width = matchParentSize(),
            paddings = edgeInsets(bottom = 16)
        ),
        sectionHeader(text = "Group Members"),
        row(
            layoutMode = wrap,
            paddings = edgeInsets(
                top = 16,
                bottom = 16,
                left = 16,
                right = 16
            ),
            itemSpacing = 8,
            lineSpacing = 8,
            items = getGroupService(user.second).map { person ->
                personChip(text = person.name)
            }
        ),
        sectionHeader(text = "Group Password"),
        text(
            text = getGroupPasswordService(user.second),
            fontSize = 32,
            alignmentHorizontal = center,
            width = matchParentSize(),
            background = listOf(solidBackground(color = color("#20000000"))),
            border = border(cornerRadius = 16),
            paddings = edgeInsets(
                top = 16,
                bottom = 16,
                left = 32,
                right = 32
            )
        )
    )
)